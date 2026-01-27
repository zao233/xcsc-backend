package com.atcdi.xcsc.controller;

import com.atcdi.common.annotation.Anonymous;
import com.atcdi.common.annotation.Log;
import com.atcdi.common.core.controller.BaseController;
import com.atcdi.common.core.domain.AjaxResult;
import com.atcdi.common.core.domain.model.LoginUser;
import com.atcdi.common.enums.BusinessType;
import com.atcdi.common.utils.poi.ExcelUtil;
import com.atcdi.xcsc.domain.FilePathMapping;
import com.atcdi.xcsc.domain.FileProcessMessage;
import com.atcdi.xcsc.service.IFilePathMappingService;
import com.atcdi.xcsc.service.ISysFileService;
import com.atcdi.xcsc.service.impl.AsyncMediaProcessService;
import com.atcdi.xcsc.service.impl.MinioSysFileServiceImpl;
import com.atcdi.xcsc.util.CaptureTimeUtil;
import com.atcdi.xcsc.util.FileInfoExtractor;
import com.atcdi.xcsc.util.MinioConfig;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.CompletableFuture;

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
    private RabbitTemplate rabbitTemplate;
    @Autowired
    private MinioConfig minioConfig;

    // RabbitMQ队列名称
    @Value("${rabbit.queue.file-process}")
    private String FILE_PROCESS_QUEUE;
    /**
     * 查询文件列表
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:FilePathMapping:list')")
    @GetMapping("/list")
    @Anonymous
    public AjaxResult list(FilePathMapping FilePathMapping) {
        List<FilePathMapping> list = filePathMappingService.selectFilePathMappingList(FilePathMapping);
        return success(list);
    }

    /**
     * 首页文件列表,按照日期进行分类
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:FilePathMapping:indexlist')")
    @GetMapping("/index/list")
    @Anonymous
    public AjaxResult indexList(FilePathMapping FilePathMapping) {
        Map<LocalDate, List<FilePathMapping>> map = filePathMappingService.selectFilePathMappingMap(FilePathMapping);
        return success(map);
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
    public AjaxResult add(@RequestBody FilePathMapping FilePathMapping) {
        return toAjax(filePathMappingService.insertFilePathMapping(FilePathMapping));
    }

    /**
     * 修改文件
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:FilePathMapping:edit')")
    @Log(title = "修改文件", businessType = BusinessType.UPDATE)
    @PutMapping
    @Anonymous
    public AjaxResult edit(@RequestBody FilePathMapping FilePathMapping) {
        return toAjax(filePathMappingService.updateFilePathMapping(FilePathMapping));
    }

    /**
     * 删除文件
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:FilePathMapping:remove')")
    @Log(title = "删除文件", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    @Anonymous
    public AjaxResult remove(@PathVariable Long[] ids) {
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
    ) {
        if (files.length != eventTimes.length) {
            throw new RuntimeException("文件数量和创建时间不一致");
        }
        // 上传文件路径
        List<FilePathMapping> filePathMappingList = new ArrayList<>();

        LoginUser loginUser = getLoginUser();
        String username = loginUser.getUsername();

        for (int i = 0; i < files.length; i++) {
            MultipartFile file = files[i];
            if (file.isEmpty()) {
                throw new IllegalArgumentException("第" + (i+1) + "个文件为空");
            }

            // 1. 同步操作：保存文件到本地临时目录（避免MultipartFile流关闭问题）
            String tempFilePath = sysFileService.saveToTempFile(file);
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
            String eventTime = getCaptureTime(file, eventTimes[i]);
            mapping.setTimeInfo(eventTime);
            mapping.setLocalPath(folderPath + "/" + file.getOriginalFilename()); // 暂存目标路径
            mapping.setMinioPath("http://172.16.133.149:9000" + "/" + bucketName + "/" + mapping.getLocalPath() );
            mapping.setCoverPath(null); // 缩略图/封面暂为空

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
            message.setEventTime(eventTime);
            message.setCreateBy(username);
            message.setTempFilePath(tempFilePath);
            message.setFileMappingId(mappingId);

            // 4. 发送到RabbitMQ（异步处理）
            rabbitTemplate.convertAndSend(FILE_PROCESS_QUEUE, message);
        }

        // 立即返回上传完成的响应给前端
        return success("文件上传成功，正在后台处理转码和缩略图生成，处理完成后将更新");
    }
}
