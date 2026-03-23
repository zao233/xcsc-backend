package com.atcdi.xcsc.controller;

import com.atcdi.common.annotation.Anonymous;
import com.atcdi.common.annotation.Log;
import com.atcdi.common.constant.HttpStatus;
import com.atcdi.common.core.controller.BaseController;
import com.atcdi.common.core.domain.AjaxResult;
import com.atcdi.common.core.domain.entity.SysUser;
import com.atcdi.common.core.domain.model.LoginUser;
import com.atcdi.common.core.page.TableDataInfo;
import com.atcdi.common.enums.BusinessType;
import com.atcdi.common.exception.ServiceException;
import com.atcdi.common.utils.SecurityUtils;
import com.atcdi.common.utils.file.FileUploadUtils;
import com.atcdi.common.utils.file.MimeTypeUtils;
import com.atcdi.common.utils.poi.ExcelUtil;
import com.atcdi.xcsc.domain.FileCollection;
import com.atcdi.xcsc.domain.FilePathMapping;
import com.atcdi.xcsc.domain.FileProcessMessage;
import com.atcdi.xcsc.service.IFileCollectionService;
import com.atcdi.xcsc.service.IFilePathMappingService;
import com.atcdi.xcsc.service.ISysFileService;
import com.atcdi.xcsc.service.impl.MinioSysFileServiceImpl;
import com.atcdi.xcsc.util.*;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.web.bind.annotation.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

import static com.atcdi.common.utils.file.FileUploadUtils.validateChunkMergeWhitelist;
import static com.atcdi.common.utils.file.UploadFileValidateUtils.getLowerExt;

import com.atcdi.common.utils.StringUtils;

/**
 * 文件逻辑
 *
 * @author atcdi
 * @date 2025-09-26
 */
@RestController
@RequestMapping("/file")
public class FilePathMappingController extends BaseController {
    @Autowired
    private IFilePathMappingService filePathMappingService;
    @Autowired
    private ISysFileService sysFileService;
    @Autowired
    private FileInfoExtractor fileInfoExtractor;
    @Autowired
    private IFileCollectionService fileCollectionService;
    @Autowired
    private RabbitTemplate rabbitTemplate;
    @Autowired
    private MinioConfig minioConfig;
    @Autowired
    private UploadConfig uploadConfig;

    // RabbitMQ队列名称
    @Value(value = "${spring.rabbitmq.queue.file-process}")
    private String FILE_PROCESS_QUEUE;

    /**
     * 获取文件编辑 Key（5分钟有效）
     *
     * 入参：fileId
     * 校验：必须登录
     * 生成规则：base64(fileId + "_" + userId + "_" + 时间戳)
     */
    @GetMapping("/getFileEditKey")
    public AjaxResult getFileEditKey(@RequestParam("fileId") Long fileId) {
        if (fileId == null) {
            return AjaxResult.error(HttpStatus.WARN, "fileId不能为空");
        }

        // 登录校验：未登录时 SecurityUtils.getLoginUser() 可能抛异常，统一转业务异常/错误返回
        LoginUser loginUser;
        try {
            loginUser = SecurityUtils.getLoginUser();
        } catch (Exception e) {
            return AjaxResult.error(HttpStatus.UNAUTHORIZED, "未登录或登录已失效");
        }
        if (loginUser == null || loginUser.getUser() == null || loginUser.getUser().getUserId() == null) {
            return AjaxResult.error(HttpStatus.UNAUTHORIZED, "未登录或登录已失效");
        }

        Long userId = loginUser.getUser().getUserId();
        long ts = System.currentTimeMillis();
        String raw = fileId + "_" + userId + "_" + ts;
        String fileKey = Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));

        Map<String, Object> data = new HashMap<>();
        data.put("fileKey", fileKey);
        data.put("expiresInSeconds", 300);
        data.put("expireAt", ts + 300_000L);

        return AjaxResult.success("获取成功", data);
    }

    /**
     * 校验 fileKey 是否合法（与 getFileEditKey 完全配套）
     * @param fileId 前端传入的文件ID
     * @param fileKey 前端传入的fileKey
     * @return 合法=true，不合法=false
     */
    private boolean validFileEditKey(Long fileId, String fileKey) {
        // 1. 判空
        if (fileId == null || StringUtils.isBlank(fileKey)) {
            return false;
        }

        // 2. 获取当前登录用户（必须和上面接口用同一个获取方式）
        LoginUser loginUser = SecurityUtils.getLoginUser();
        if (loginUser == null || loginUser.getUser() == null || loginUser.getUser().getUserId() == null) {
            return false;
        }
        Long currentUserId = loginUser.getUser().getUserId();

        try {
            // 3. Base64 解码
            byte[] decoded = Base64.getDecoder().decode(fileKey);
            String raw = new String(decoded, StandardCharsets.UTF_8);

            // 4. 拆分格式：fileId_userId_timestamp
            String[] parts = raw.split("_");
            if (parts.length != 3) {
                return false;
            }

            Long reqFileId = Long.parseLong(parts[0]);
            Long reqUserId = Long.parseLong(parts[1]);
            long reqTs = Long.parseLong(parts[2]);

            // 5. 校验 文件ID 一致
            if (!fileId.equals(reqFileId)) {
                return false;
            }

            // 6. 校验 用户ID 一致（防止用别人的fileKey）
            if (!currentUserId.equals(reqUserId)) {
                return false;
            }

            // 7. 校验 5分钟内有效（300_000 毫秒 = 5分钟）
            long now = System.currentTimeMillis();
            if (now - reqTs > 300_000L) {
                return false;
            }

            // 全部校验通过
            return true;

        } catch (Exception e) {
            // 解码失败、格式错误、数字转换失败 一律不通过
            return false;
        }
    }
    /**
     * 查询文件列表
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:FilePathMapping:list')")
    @GetMapping("/listByFolderId")
//    @Anonymous
    public AjaxResult listByFolderId(String folderId) {
        List<FilePathMapping> list = filePathMappingService.selectFilePathMappingListByFolderId(folderId);
        return success(list);
    }

    /**
     * 通用方法 查询文件列表
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:FilePathMapping:list')")
    @GetMapping("/list")
//    @Anonymous
    public AjaxResult list(FilePathMapping FilePathMapping) {
        List<FilePathMapping> list = filePathMappingService.selectFilePathMappingList(FilePathMapping);
        return success(list);
    }
    /**
     * 通用方法 查询文件列表 分页
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:FilePathMapping:list')")
    @GetMapping("/listPage")
//    @Anonymous
    public TableDataInfo listPage(FilePathMapping FilePathMapping) {
        startPage();
        List<FilePathMapping> list = filePathMappingService.selectFilePathMappingList(FilePathMapping);
        return getDataTable(list);
    }

    /**
     * 统计文件总数（同 /file/list 的筛选条件与权限过滤）
     */
    @GetMapping("/count")
//    @Anonymous
    public AjaxResult count(FilePathMapping filePathMapping) {
        long count = filePathMappingService.countFilePathMapping(filePathMapping);
        return success(count);
    }

    /**
     * 根据部门ID统计素材数量
     */
    @GetMapping("/countByDeptId")
//    @Anonymous
    public AjaxResult countByDeptId(@RequestParam("deptId") Long deptId) {
        long count = filePathMappingService.countFilePathMappingByDeptId(deptId);
        return success(count);
    }

    // 加登录校验 → 收藏是用户专属操作，禁止匿名访问（否则会报“获取不到当前用户”错）
    @GetMapping("/collect/list")
    public AjaxResult collectList(FilePathMapping filePathMapping) {
        // 分步查询：1.查当前用户收藏fileId  2.按fileId查文件详情（带筛选+权限）
        List<Long> collectFileIds = fileCollectionService.selectCollectFileIdsByCurrentUser();
        List<FilePathMapping> fileList = filePathMappingService.selectFileListByFileIds(filePathMapping, collectFileIds);
        return success(fileList);
    }

    // ========== 收藏/取消/检查（全加隐含的登录校验，禁止匿名） ==========
    @PostMapping("/collect/{fileId}")
    public AjaxResult addCollect(@PathVariable Long fileId) {
        int result = fileCollectionService.addFileCollect(fileId);
        // 优化：失败提示更具体，和Service层的幂等逻辑对应（用户能明确知道失败原因）
        return result > 0 ? success("收藏成功") : error("收藏失败，文件已收藏或文件不存在");
    }

    @DeleteMapping("/collect/{fileId}")
    public AjaxResult cancelCollect(@PathVariable Long fileId) {
        int result = fileCollectionService.cancelFileCollectByCurrentUser(fileId);
        // 优化：失败提示更具体
        return result > 0 ? success("取消收藏成功") : error("取消收藏失败，文件未收藏或文件不存在");
    }

    @GetMapping("/collect/check/{fileId}")
    public AjaxResult checkCollect(@PathVariable Long fileId) {
        boolean isCollected = fileCollectionService.isFileCollectedByCurrentUser(fileId);
        return success(isCollected);
    }

    /**
     * 首页文件列表,按照日期进行分类
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:FilePathMapping:indexlist')")
    @GetMapping("/index/list")
//    @Anonymous
    public AjaxResult indexList(@RequestParam(defaultValue = "20") int days,
                                @RequestParam(defaultValue = "20") int limitPerDay
    ) {

        SysUser user = SecurityUtils.getLoginUser().getUser();

        Map<LocalDate, List<FilePathMapping>> map =
                filePathMappingService.selectIndexFileMap(
                        days,
                        limitPerDay,
                        user
                );

        return AjaxResult.success(map);
    }


    /**
     * 手动出发AI标注
     *
     * @return
     */
    @Log(title = "手动AI标注", businessType = BusinessType.UPDATE)
    @GetMapping("/handle")
//    @Anonymous
    public AjaxResult handleAi(FilePathMapping FilePathMapping) {
        List<FilePathMapping> filePathMappingList = filePathMappingService.BatchAiAnnotationByFilePathMapping(FilePathMapping);
        return success(filePathMappingList);
    }

    /**
     * 导出文件列表
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:FilePathMapping:export')")
    @PostMapping("/export")
//    @Anonymous
    public void export(HttpServletResponse response, FilePathMapping FilePathMapping) {
        List<FilePathMapping> list = filePathMappingService.selectFilePathMappingList(FilePathMapping);
        ExcelUtil<FilePathMapping> util = new ExcelUtil<FilePathMapping>(FilePathMapping.class);
        util.exportExcel(response, list, "文件数据");
    }

    /**
     * 获取文件详细信息
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:FilePathMapping:query')")
    @GetMapping(value = "/{id}")
//    @Anonymous
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        return success(filePathMappingService.selectFilePathMappingById(id));
    }

    /**
     * 批量获取文件详细信息
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:FilePathMapping:querys')")
    @PostMapping(value = "/ids")
    public AjaxResult batchGetInfo(@RequestBody Long[] idList)
    {
        // 入参校验：避免空数组或null
        if (idList == null || idList.length == 0) {
            return error("ID 数组不能为空");
        }
        // 调用 Service 批量查询
        List<FilePathMapping> filePathMappingList = filePathMappingService.selectFilePathMappingByIds(idList);
        return success(filePathMappingList);
    }

    /**
     * 新增文件
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:FilePathMapping:add')")

    @PostMapping
//    @Anonymous
    public AjaxResult add(@RequestBody FilePathMapping FilePathMapping) throws Exception{
        return toAjax(filePathMappingService.insertFilePathMapping(FilePathMapping));
    }

    /**
     * 修改文件
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:FilePathMapping:edit')")
    @Log(title = "修改文件", businessType = BusinessType.UPDATE)
    @PutMapping
//    @Anonymous
//    public AjaxResult edit(@RequestBody FilePathMapping FilePathMapping) throws Exception{
//        String fileName = FilePathMapping.getFileName();
//        if (StringUtils.isEmpty(fileName)) {
//            return AjaxResult.error(HttpStatus.WARN, "文件名不能为空，无法校验文件类型");
//        }
//        String ext = getLowerExt(fileName);
//        if (!FileUploadUtils.isAllowedExtension(ext, MimeTypeUtils.DEFAULT_ALLOWED_EXTENSION)) {
//            return AjaxResult.error(HttpStatus.WARN,
//                    "不支持的文件类型：" + fileName + "，仅允许：" + String.join(",", MimeTypeUtils.DEFAULT_ALLOWED_EXTENSION));
//        }
//
//        return toAjax(filePathMappingService.updateFilePathMapping(FilePathMapping));
//    }
    public AjaxResult edit(
            @RequestBody FilePathMapping filePathMapping,@RequestParam("fileKey") String fileKey) throws Exception {
        // ========== 1. 基础校验 ==========
        Long fileId = filePathMapping.getId();
        String fileName = filePathMapping.getFileName();

        if (fileId == null) {
            return AjaxResult.error(HttpStatus.WARN, "文件ID不能为空");
        }
        if (StringUtils.isBlank(fileKey)) {
            return AjaxResult.error(HttpStatus.WARN, "修改凭证不能为空，请刷新后重试");
        }
        if (StringUtils.isEmpty(fileName)) {
            return AjaxResult.error(HttpStatus.WARN, "文件名不能为空，无法校验文件类型");
        }

        // ========== 2. 核心校验：fileKey（不查库、不入库） ==========
        boolean valid = validFileEditKey(fileId, fileKey);
        if (!valid) {
            return AjaxResult.error(HttpStatus.FORBIDDEN, "修改凭证无效、已过期或不匹配");
        }

        // ========== 3. 原有白名单校验（保留） ==========
        String ext = getLowerExt(fileName);
        if (!FileUploadUtils.isAllowedExtension(ext, MimeTypeUtils.DEFAULT_ALLOWED_EXTENSION)) {
            return AjaxResult.error(HttpStatus.WARN,
                    "不支持的文件类型：" + fileName + "，仅允许：" + String.join(",", MimeTypeUtils.DEFAULT_ALLOWED_EXTENSION));
        }

        // 1. 查询数据库中原始的文件信息
        FilePathMapping oldFile = filePathMappingService.selectFilePathMappingById(fileId);
        if (oldFile == null) {
            return AjaxResult.error(HttpStatus.WARN, "文件不存在");
        }

        // 2. 获取 原后缀 和 新后缀（统一小写）
        String oldExt = getLowerExt(oldFile.getFileName());
        String newExt = getLowerExt(fileName);

        // 3. 后缀不一致 → 直接拦截
        if (!oldExt.equalsIgnoreCase(newExt)) {
            return AjaxResult.error(HttpStatus.WARN,
                    "禁止修改文件后缀！原后缀：." + oldExt + "，当前后缀：." + newExt);
        }

        // ========== 5. 执行更新 ==========
        return toAjax(filePathMappingService.updateFilePathMapping(filePathMapping));
    }

    /**
     * 删除文件
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:FilePathMapping:remove')")
    @Log(title = "删除文件", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
//    @Anonymous
    public AjaxResult remove(@PathVariable Long[] ids) throws Exception{
//        List<String> filePath = new ArrayList<>();
        List<String> filePath = filePathMappingService.selectMinioPathMappingByIds(ids);
        boolean minioDeleteSuccess = sysFileService.removeObjects(filePath);
        if (!minioDeleteSuccess) {
            // MinIO 删除失败，返回明确错误信息
            return AjaxResult.error("MinIO 文件删除失败，请检查文件路径或 MinIO 连接");
        }
        return toAjax(filePathMappingService.deleteFilePathMappingByIds(ids));
    }

    /**
     * 移动文件（将文件移动到其他文件夹下）
     */
    @Log(title = "移动文件", businessType = BusinessType.UPDATE)
//    @PreAuthorize("@ss.hasPermi('xcsc:FilePathMapping:move')")
    @PutMapping("/move")
//    @Anonymous
    public AjaxResult moveFile(@RequestParam("fileId") Long fileId,
                               @RequestParam("targetFolderId") String targetFolderId) throws Exception {
        return toAjax(filePathMappingService.moveFile(fileId, targetFolderId));
    }

    /**
     * 统一获取文件拍摄/创建时间（图片解析 Exif，视频解析 FFmpeg，兜底返回最后修改时间）
     * @param file 文件
     * @return 格式化时间（yyyy-MM-dd HH:mm:ss）
     */
    private static String getCaptureTime(MultipartFile file ,String lastModifiedTime) {
        if (file == null || file.isEmpty()) {
            return null;
        }

        String fileName = file.getOriginalFilename().toLowerCase();
        // 图片类型
        if (fileName.endsWith(".jpg") || fileName.endsWith(".jpeg") || fileName.endsWith(".png") || fileName.endsWith(".bmp")|| fileName.endsWith(".gif")) {
            return CaptureTimeUtil.getImageCaptureTime(file, lastModifiedTime);
        }
        // 视频类型
        else if (fileName.endsWith(".mp4") || fileName.endsWith(".mov") || fileName.endsWith(".avi") || fileName.endsWith(".mkv")|| fileName.endsWith(".m4v")|| fileName.endsWith(".flv")) {
            return CaptureTimeUtil.getVideoShootingTime(file, lastModifiedTime);
        }
        // 其他文件：返回最后修改时间
        else {
            return lastModifiedTime; // 复用兜底逻辑
        }
    }
    /**
     * 接口1：查询已上传分块（断点续传核心）
     * GET /api/upload/check?fileHash=xxx
     */
    @GetMapping("/check")
    public AjaxResult checkUploadedChunks(@RequestParam String fileHash) {
        try {
            // 1. 验证参数
            if (fileHash == null || fileHash.trim().isEmpty()) {
                // 替换：使用AjaxResult.error + 400状态码（WARN对应400）
                return AjaxResult.error(HttpStatus.WARN, "文件哈希不能为空");
            }

            // 2. 获取该文件的临时分块目录
            File chunkDir = new File(uploadConfig.getTempUploadDir(), fileHash);
            List<Integer> uploadedChunks = new ArrayList<>();

            // 3. 读取已上传的分块索引
            if (chunkDir.exists() && chunkDir.isDirectory()) {
                File[] chunkFiles = chunkDir.listFiles((dir, name) -> name.endsWith(".chunk"));
                if (chunkFiles != null) {
                    uploadedChunks = Arrays.stream(chunkFiles)
                            .map(file -> {
                                // 从文件名（如 0.chunk）解析分块索引
                                String fileName = file.getName();
                                return Integer.parseInt(fileName.substring(0, fileName.lastIndexOf(".")));
                            })
                            .sorted()
                            .collect(Collectors.toList());
                }
            }

            // 4. 返回结果：封装data数据，使用AjaxResult.success
            Map<String, Object> result = new HashMap<>();
            result.put("uploadedChunks", uploadedChunks);
            return AjaxResult.success("查询已上传分块成功", result);

        } catch (Exception e) {
            e.printStackTrace();
            // 替换：使用AjaxResult.error + 500状态码（ERROR对应500）
            return AjaxResult.error("查询已上传分块失败：" + e.getMessage());
        }
    }

    /**
     * 接口2：上传单个分块
     * POST /api/upload/chunk
     * FormData参数：fileChunk、fileHash、chunkIndex、totalChunks、folderId、folderPath、eventTimes、fileName
     */
    @PostMapping("/chunk")
    public AjaxResult uploadChunk(
            @RequestParam("fileChunk") MultipartFile fileChunk,
            @RequestParam String fileHash,
            @RequestParam Integer chunkIndex,
            @RequestParam Integer totalChunks,
            @RequestParam(required = false) String folderId,
            @RequestParam(required = false) String folderPath,
            @RequestParam(required = false) String eventTimes,
            @RequestParam(required = false) String fileName,
            @RequestParam(required = false) String contentType
    ) throws  Exception{
        // ========== 1. 基础参数校验 ==========
        if (fileChunk == null || fileChunk.isEmpty()) {
            return AjaxResult.error(HttpStatus.WARN, "分块文件不能为空");
        }
        if (StringUtils.isEmpty(fileHash)) {
            return AjaxResult.error(HttpStatus.WARN, "文件哈希不能为空");
        }
        if (chunkIndex == null || totalChunks == null) {
            return AjaxResult.error(HttpStatus.WARN, "分块索引和总分块数不能为空");
        }

//        // ========== 1.1 上传文件类型限制（后缀 + Content-Type 白名单校验：复用公共白名单与工具方法） ==========
//        // 分块上传时，fileChunk 的 originalFilename 通常是 blob/part，需以前端传入的 fileName 为准
//        String effectiveFileName = StringUtils.isNotEmpty(fileName) ? fileName : fileChunk.getOriginalFilename();
//        String effectiveContentType = StringUtils.isNotEmpty(contentType) ? contentType : fileChunk.getContentType();
//        AjaxResult validateResult = validateChunkMergeWhitelist(effectiveFileName, effectiveContentType);
//        if (validateResult != null) {
//            return validateResult;
//        }

        // ========== 2. 路径与文件对象构建 ==========
        // 构建分块目录（绝对路径，无相对路径）
        File chunkDir = new File(uploadConfig.getTempUploadDir(), fileHash);
        // 构建分块文件（如：0.chunk）
        File chunkFile = new File(chunkDir, chunkIndex + ".chunk");

        try {
            // ========== 3. 权限预检查（排障关键） ==========
            // 检查根目录是否可写
            if (!uploadConfig.isDirectoryWritable(uploadConfig.getTempUploadDir())) {
                return AjaxResult.error(HttpStatus.ERROR,
                        "临时根目录无写入权限：" + uploadConfig.getTempUploadDir());
            }

            // ========== 4. 保存分块文件（核心：使用可靠工具类） ==========
            uploadConfig.saveFile(fileChunk, chunkFile);

            // ========== 5. 分块大小验证 ==========
            long actualSize = chunkFile.length();
            // 非最后一个分块，必须等于16MB；最后一个分块可以小于等于16MB
            if (chunkIndex < totalChunks - 1 && actualSize != UploadConfig.CHUNK_SIZE) {
                // 删除异常分块
                if (chunkFile.exists()) {
                    chunkFile.delete();
                }
                return AjaxResult.error(HttpStatus.WARN,
                        String.format("分块%d大小异常：实际%d字节，预期%d字节",
                                chunkIndex, actualSize, UploadConfig.CHUNK_SIZE));
            }

            // ========== 6. 返回成功 ==========
            return AjaxResult.success(String.format("分块%d上传成功（大小：%d字节）",
                    chunkIndex, actualSize));

        } catch (IOException e) {
            // ========== 异常处理 ==========
            e.printStackTrace();
            // 清理残留文件
            if (chunkFile.exists()) {
                chunkFile.delete();
            }
            return AjaxResult.error(HttpStatus.ERROR,
                    "分块" + chunkIndex + "上传失败：" + e.getMessage());
        }
    }

    /**
     * 接口3：合并分块
     * POST /api/upload/merge
     * JSON参数：fileHash、fileName、totalChunks、folderId、folderPath
     */
    @PostMapping("/merge")
    public AjaxResult mergeChunks(@RequestBody Map<String, Object> params) {
        try {
            // 1. 解析参数
            String fileHash = (String) params.get("fileHash");
            String fileName = (String) params.get("fileName");
            Integer totalChunks = (Integer) params.get("totalChunks");
            String folderId = (String) params.get("folderId");
            String folderPath = (String) params.get("folderPath");
            String eventTimes = (String) params.get("eventTimes");
            String contentType = (String) params.get("contentType");

            // 2. 验证参数
            if (fileHash == null || fileHash.trim().isEmpty()) {
                return AjaxResult.error(HttpStatus.WARN, "文件哈希不能为空");
            }
            if (fileName == null || fileName.trim().isEmpty()) {
                return AjaxResult.error(HttpStatus.WARN, "文件名不能为空");
            }
            if (totalChunks == null || totalChunks <= 0) {
                return AjaxResult.error(HttpStatus.WARN, "总分块数必须大于0");
            }

            // 2.1 合并前类型白名单校验：后缀 + Content-Type
            AjaxResult validateResult = validateChunkMergeWhitelist(fileName, contentType);
            if (validateResult != null) {
                return validateResult;
            }

            // 3. 检查分块是否完整
            File chunkDir = new File(uploadConfig.getTempUploadDir(), fileHash);
            if (!chunkDir.exists()) {
                return AjaxResult.error(HttpStatus.WARN, "分块目录不存在，合并失败");
            }

            // 复用check接口的逻辑获取已上传分块
            List<Integer> uploadedChunks = new ArrayList<>();
            File[] chunkFiles = chunkDir.listFiles((dir, name) -> name.endsWith(".chunk"));
            if (chunkFiles != null) {
                uploadedChunks = Arrays.stream(chunkFiles)
                        .map(file -> {
                            String name = file.getName();
                            return Integer.parseInt(name.substring(0, name.lastIndexOf(".")));
                        })
                        .sorted()
                        .collect(Collectors.toList());
            }

            if (uploadedChunks.size() != totalChunks) {
                return AjaxResult.error(HttpStatus.WARN,
                        "分块不完整：已上传" + uploadedChunks.size() + "块，需要" + totalChunks + "块");
            }

            // 4. 创建最终文件目录（支持folderId和folderPath分层）
            File finalDir = new File(uploadConfig.getFinalUploadDir());
            if (folderId != null && !folderId.trim().isEmpty()) {
                finalDir = new File(finalDir, folderId);
            }
            if (folderPath != null && !folderPath.trim().isEmpty()) {
                // 处理路径分隔符（兼容Windows/Linux）
                String[] pathParts = folderPath.split("/");
                for (String part : pathParts) {
                    if (!part.trim().isEmpty()) {
                        finalDir = new File(finalDir, part);
                    }
                }
            }
            if (!finalDir.exists()) {
                finalDir.mkdirs();
            }

            // 5. 合并分块到最终文件
            File finalFile = new File(finalDir, fileName);

            if (finalFile.exists()) {
                return AjaxResult.error(HttpStatus.WARN, "当前目录已存在同名文件，请修改文件名后上传");
            }

            try (FileOutputStream fos = new FileOutputStream(finalFile, true)) {
                for (int i = 0; i < totalChunks; i++) {
                    File chunkFile = new File(chunkDir, i + ".chunk");
                    if (!chunkFile.exists()) {
                        throw new Exception("分块 " + i + " 缺失，合并失败");
                    }
                    // 读取分块内容并写入最终文件
                    Files.copy(chunkFile.toPath(), fos);
                    // 删除已合并的分块（可选，也可批量删除）
                    chunkFile.delete();
                    System.out.println("合并分块已删除");
                }
            }

            // 6. 删除临时分块目录
            deleteDirectory(chunkDir);

            // 7. 返回结果：封装文件信息
            Map<String, Object> result = new HashMap<>();
//            result.put("fileName", fileName);
//            result.put("filePath", finalFile.getAbsolutePath());
//            result.put("message", "文件合并成功");
//            return AjaxResult.success("文件合并成功", result);
            MultipartFile mergedMultipartFile = new LocalMultipartFile(finalFile, fileName, contentType);
//            String finalPath = finalDir + File.separator + fileName;
            String finalPath = finalDir + File.separator + fileName;
            result = processCompleteFile(mergedMultipartFile, eventTimes, folderId, folderPath, finalPath);
            return AjaxResult.success("文件上传成功，正在后台处理转码和缩略图生成，处理完成后将更新", result);

        } catch (Exception e) {
            e.printStackTrace();
            return AjaxResult.error("文件合并失败：" + e.getMessage());
        }
    }

    /**
     * 递归删除目录及文件
     */
    private void deleteDirectory(File file) {
        if (file == null || !file.exists()) {
            return;
        }
        if (file.isDirectory()) {
            File[] files = file.listFiles();
            if (files != null) {
                for (File f : files) {
                    deleteDirectory(f);
                }
            }
        }
        file.delete();
    }



    // ---------------------------------------------------------
// 内部类：将本地 File 包装为 MultipartFile
// ---------------------------------------------------------
    public static class LocalMultipartFile implements MultipartFile {
        private final File file;
        private final String originalFilename;
        private final String contentType;

        public LocalMultipartFile(File file, String originalFilename, String contentType) {
            this.file = file;
            this.originalFilename = originalFilename;
            this.contentType = contentType;
        }

        @Override
        public String getName() { return "files"; }
        @Override
        public String getOriginalFilename() { return originalFilename; }
        @Override
        public String getContentType() { return contentType; }
        @Override
        public boolean isEmpty() { return file.length() == 0; }
        @Override
        public long getSize() { return file.length(); }
        @Override
        public byte[] getBytes() throws IOException { return Files.readAllBytes(file.toPath()); }
        @Override
        public InputStream getInputStream() throws IOException { return new FileInputStream(file); }
        @Override
        public void transferTo(File dest) throws IOException, IllegalStateException {
            // 如果 processCompleteFile 内部调用了 transferTo，这里实现简单的移动或拷贝
            Files.copy(file.toPath(), dest.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
    }

    // 提取原有文件处理逻辑为独立方法
    private AjaxResult processCompleteFile(MultipartFile file, String eventTime, String folderId, String folderPath, String finalPath) throws Exception {
        if (file.isEmpty()) {
            throw new IllegalArgumentException("文件为空");
        }

        // 原有逻辑开始
        List<FilePathMapping> filePathMappingList = new ArrayList<>();
        LoginUser loginUser = getLoginUser();
        String username = loginUser.getUsername();

        // 1. 同步操作：保存文件到本地临时目录
//        String tempFilePath = sysFileService.saveToTempFile(file);
        String tempFilePath = finalPath;
        String bucketName = minioConfig.getBucketName();

        // 2. 同步操作：保存基础记录到数据库
        FilePathMapping mapping = new FilePathMapping();
        mapping.setCreateTime(new Date());
        mapping.setFolderId(folderId);
        mapping.setAnnotationStatus("0");
        mapping.setCreateBy(username);
        mapping.setFileName(file.getOriginalFilename());
        mapping.setFileSize(String.valueOf(fileInfoExtractor.getFileSizeInMB(file)));
        mapping.setFileType(fileInfoExtractor.getFileType(file));
        mapping.setFileResolution(fileInfoExtractor.getImageResolution(file));
        String eventTimeFinal = getCaptureTime(file, eventTime);
        mapping.setTimeInfo(eventTimeFinal);
        mapping.setLocalPath(folderPath + "/" + file.getOriginalFilename());
        mapping.setMinioPath("http://172.16.133.149:9000" + "/" + bucketName + "/" + mapping.getLocalPath());
        mapping.setCoverPath(null);

        // 保存并获取ID
        filePathMappingService.insertFilePathMapping(mapping);
        Long mappingId = mapping.getId();
        System.out.println("保存文件成功，文件ID为：" + mappingId);
        filePathMappingList.add(mapping);

        // 3. 封装异步消息
        FileProcessMessage message = new FileProcessMessage();
        message.setOriginalFilename(file.getOriginalFilename());
        message.setContentType(file.getContentType());
        message.setFileSize(file.getSize());
        message.setFolderPath(folderPath);
        message.setFolderId(folderId);
        message.setEventTime(eventTimeFinal);
        message.setCreateBy(username);
        message.setTempFilePath(tempFilePath);
        message.setFileMappingId(mappingId);

        // 携带当前登录用户快照（Consumer侧拿不到SecurityContext）
        try {
            message.setLoginUser(SecurityUtils.getLoginUser().getUser());
        } catch (Exception ignored) {
            // 兼容匿名/无登录上下文场景
        }

        // 4. 发送到RabbitMQ（异步处理）
        rabbitTemplate.convertAndSend(FILE_PROCESS_QUEUE, message);

        return success("文件上传成功，正在后台处理转码和缩略图生成，处理完成后将更新");
    }
}
