//package com.atcdi.xcsc.service.impl;
//
//import io.minio.MinioClient;
//import io.minio.PutObjectArgs;
//import org.springframework.beans.factory.annotation.Autowired;
//import org.springframework.scheduling.annotation.Async;
//import org.springframework.stereotype.Service;
//import java.io.*;
//
//@Service
//public class AsyncUploadService {
//
//    @Autowired
//    private MinioSysFileServiceImpl fileService;
//
//    @Autowired
//    private MinioClient minioClient;
//
//    /**
//     * 异步处理视频转码与上传
//     */
//    @Async("taskExecutor") // 确保你在 SpringBoot 启动类开启了 @EnableAsync
//    public void processVideoAsync(File tempInputFile, String filePath, String bucketName, String originalFilename) {
//        File tempOutputFile = null;
//        File thumbTempFile = null;
//        try {
//            // 1. 生成封面 (视频截图)
//            String coverFileName = fileService.generateThumbFileName(originalFilename, "video_cover");
//            thumbTempFile = fileService.createCustomTempFile("video_cover_", "jpg");
//            fileService.generateVideoCover(tempInputFile.getAbsolutePath(), thumbTempFile);
//            fileService.uploadThumbToMinIO(thumbTempFile, coverFileName);
//
//            // 2. 执行耗时的转码逻辑
//            tempOutputFile = fileService.createCustomTempFile("video_h264_output_", "mp4");
//            fileService.transcodeToH264(tempInputFile.getAbsolutePath(), tempOutputFile.getAbsolutePath());
//
//            // 3. 修正路径并上传至 MinIO
//            String finalPath = fileService.adjustOutputFilePath(filePath, "mp4");
//            try (InputStream is = new FileInputStream(tempOutputFile)) {
//                minioClient.putObject(
//                        PutObjectArgs.builder()
//                                .bucket(bucketName)
//                                .object(finalPath)
//                                .stream(is, tempOutputFile.length(), -1)
//                                .contentType("video/mp4")
//                                .build()
//                );
//            }
//            // 这里可以添加逻辑：更新数据库中对应素材的状态为“已完成”
//
//            System.out.println("异步转码处理完成并上传成功: " + finalPath);
//
//        } catch (Exception e) {
//            System.err.println("异步转码失败: " + e.getMessage());
//            e.printStackTrace();
//        } finally {
//            // 清理所有临时文件
//            fileService.deleteTempFile(tempInputFile);
//            fileService.deleteTempFile(tempOutputFile);
//            fileService.deleteTempFile(thumbTempFile);
//        }
//    }
//}