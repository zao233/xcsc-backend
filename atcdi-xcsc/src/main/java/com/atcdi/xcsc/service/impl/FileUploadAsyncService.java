package com.atcdi.xcsc.service.impl;

import com.atcdi.xcsc.domain.FilePathMapping;
import com.atcdi.xcsc.service.IFilePathMappingService;
import com.atcdi.xcsc.service.ISysFileService;
import com.atcdi.xcsc.util.CaptureTimeUtil;
import com.atcdi.xcsc.util.FileInfoExtractor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * 文件上传异步处理Service
 */
@Service
public class FileUploadAsyncService {

    @Resource
    private ISysFileService sysFileService;
    @Resource
    private FileInfoExtractor fileInfoExtractor;
    @Resource
    private IFilePathMappingService filePathMappingService;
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
     * 异步处理文件上传逻辑（保留原有所有逻辑）
     */
    @Async("fileUploadExecutor")
    public void asyncHandleFileUpload(MultipartFile[] files, String[] eventTimes, String folderId,
                                      String folderPath, String username) {
        try {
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
                mapping.setCreateBy(username);
                mapping.setFileName(file.getOriginalFilename());
                mapping.setFileSize(String.valueOf(fileInfoExtractor.getFileSizeInMB(file)));
                mapping.setFileType(fileInfoExtractor.getFileType(file));
                mapping.setFileResolution(fileInfoExtractor.getImageResolution(file));
                String eventTime = getCaptureTime(file, eventTimes[i]);
                mapping.setTimeInfo(eventTime);
                mapping.setLocalPath(localPath);
                mapping.setCoverPath(filePathMapping.getCoverPath());
                filePathMappingList.add(mapping);
            }
            filePathMappingService.insertBatchFilePathMapping(filePathMappingList);
        } catch (Exception e) {
            // 此处可添加日志记录、异常告警等逻辑
            e.printStackTrace();
        }
    }

}