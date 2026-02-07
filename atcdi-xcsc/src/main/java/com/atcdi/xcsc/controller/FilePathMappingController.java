package com.atcdi.xcsc.controller;

import com.atcdi.common.annotation.Anonymous;
import com.atcdi.common.annotation.Log;
import com.atcdi.common.core.controller.BaseController;
import com.atcdi.common.core.domain.AjaxResult;
import com.atcdi.common.core.domain.entity.SysUser;
import com.atcdi.common.enums.BusinessType;
import com.atcdi.common.utils.SecurityUtils;
import com.atcdi.common.utils.poi.ExcelUtil;
import com.atcdi.xcsc.domain.FileCollection;
import com.atcdi.xcsc.domain.FilePathMapping;
import com.atcdi.xcsc.service.IFileCollectionService;
import com.atcdi.xcsc.service.IFilePathMappingService;
import com.atcdi.xcsc.service.ISysFileService;
import com.atcdi.xcsc.util.CaptureTimeUtil;
import com.atcdi.xcsc.util.FileInfoExtractor;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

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

    /**
     * 查询文件列表
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:FilePathMapping:list')")
    @GetMapping("/listByFolderId")
    @Anonymous
    public AjaxResult list(String folderId) {
        List<FilePathMapping> list = filePathMappingService.selectFilePathMappingListByFolderId(folderId);
        return success(list);
    }

    /**
     * 通用方法 查询文件列表
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:FilePathMapping:list')")
    @GetMapping("/list")
    @Anonymous
    public AjaxResult list(FilePathMapping FilePathMapping) {
        List<FilePathMapping> list = filePathMappingService.selectFilePathMappingList(FilePathMapping);
        return success(list);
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
    @Anonymous
    public AjaxResult indexList(
            @RequestParam(defaultValue = "20") int days,
            @RequestParam(defaultValue = "20") int limitPerDay) {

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
    @Anonymous
    public AjaxResult handleAi(FilePathMapping FilePathMapping) {
        List<FilePathMapping> filePathMappingList = filePathMappingService.BatchAiAnnotationByFilePathMapping(FilePathMapping);
        return success(filePathMappingList);
    }

    /**
     * 导出文件列表
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:FilePathMapping:export')")
    @PostMapping("/export")
    @Anonymous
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
    @Anonymous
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
    @Anonymous
    public AjaxResult add(@RequestBody FilePathMapping FilePathMapping) throws Exception{
        return toAjax(filePathMappingService.insertFilePathMapping(FilePathMapping));
    }

    /**
     * 修改文件
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:FilePathMapping:edit')")
    @Log(title = "修改文件", businessType = BusinessType.UPDATE)
    @PutMapping
    @Anonymous
    public AjaxResult edit(@RequestBody FilePathMapping FilePathMapping) throws Exception{
        return toAjax(filePathMappingService.updateFilePathMapping(FilePathMapping));
    }

    /**
     * 删除文件
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:FilePathMapping:remove')")
    @Log(title = "删除文件", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    @Anonymous
    public AjaxResult remove(@PathVariable Long[] ids) throws Exception{
//        List<String> filePath = new ArrayList<>();
        List<String> filePath = filePathMappingService.selectMinioPathMappingByIds(ids);
        boolean minioDeleteSuccess = sysFileService.removeObjects(filePath);
        if (!minioDeleteSuccess) {
            // MinIO删除失败，返回明确错误信息
            return AjaxResult.error("MinIO文件删除失败，请检查文件路径或MinIO连接");
        }
        return toAjax(filePathMappingService.deleteFilePathMappingByIds(ids));
    }

    /**
     * 统一获取文件拍摄/创建时间（图片解析 Exif，视频解析 FFmpeg，兜底返回最后修改时间）
     * @param file 文件
     * @return 格式化时间（yyyy-MM-dd HH:mm:ss）
     */
    public static String getCaptureTime(MultipartFile file ,String lastModifiedTime) {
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
     * 批量上传
     *
     //     * @param files
     //     * @return
     //     * @throws Exception
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:FilePathMapping:add')")
    @Log(title = "上传文件", businessType = BusinessType.INSERT)
    @PostMapping("/uploads")
    @Anonymous
    public AjaxResult uploadFiles(@RequestParam("files") MultipartFile[] files,
                                  @RequestParam("eventTimes") String[] eventTimes,
                                  @RequestParam("folderId") String folderId,
                                  @RequestParam("folderPath") String folderPath
    ) throws  Exception{
        if (files.length != eventTimes.length) {
            throw new RuntimeException("文件数量和创建时间不一致");
        }
        // 上传文件路径
        List<FilePathMapping> filePathMappingList = new ArrayList<>();
        for (int i = 0; i < files.length; i++) {
            MultipartFile file = files[i];
            String localPath = folderPath + "/" + file.getOriginalFilename();
            FilePathMapping filePathMapping = sysFileService.uploadFile(file, localPath);
            FilePathMapping mapping = new FilePathMapping();
            mapping.setCreateTime(new Date());
            mapping.setMinioPath(filePathMapping.getLocalPath());
            mapping.setFolderId(folderId);
            mapping.setAnnotationStatus("0");
            mapping.setCreateBy(getUsername());
            mapping.setFileName(file.getOriginalFilename());
            mapping.setFileSize(String.valueOf(fileInfoExtractor.getFileSizeInMB(file)));
            mapping.setFileType(fileInfoExtractor.getFileType(file));
            mapping.setFileResolution(fileInfoExtractor.getImageResolution(file));
            String eventTime = getCaptureTime(file, eventTimes[i]) ;
            mapping.setTimeInfo(eventTime);
//            mapping.setTimeInfo(eventTimes[i]);
            mapping.setLocalPath(localPath);
            mapping.setCoverPath(filePathMapping.getCoverPath());
            filePathMappingList.add(mapping);
        }
        return success(filePathMappingService.insertBatchFilePathMapping(filePathMappingList));
    }
}
