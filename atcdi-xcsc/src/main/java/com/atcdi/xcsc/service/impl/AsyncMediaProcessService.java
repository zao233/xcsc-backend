package com.atcdi.xcsc.service.impl;

import com.atcdi.xcsc.domain.FilePathMapping;
import com.atcdi.xcsc.mapper.FilePathMappingMapper;
import com.atcdi.xcsc.service.IFilePathMappingService;
import com.atcdi.xcsc.util.MinioConfig;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import jakarta.annotation.Resource;
import net.coobird.thumbnailator.Thumbnails;
import org.bytedeco.ffmpeg.global.avcodec;
import org.bytedeco.ffmpeg.global.avutil;
import org.bytedeco.javacv.FFmpegFrameGrabber;
import org.bytedeco.javacv.FFmpegFrameRecorder;
import org.bytedeco.javacv.Frame;
import org.bytedeco.javacv.Java2DFrameConverter;
import org.mybatis.logging.Logger;
import org.mybatis.logging.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.CompletableFuture;


@Service
public class AsyncMediaProcessService {

    private static final Logger log = LoggerFactory.getLogger(AsyncMediaProcessService.class);

    @Autowired
    private MinioClient minioClient;

    @Autowired
    private MinioConfig minioConfig;

    @Value("${minio.CoverBucketName}")
    private String coverBucketName;
    @Autowired
    private IFilePathMappingService filePathMappingService;
    @Autowired
    private FilePathMappingMapper filePathMappingMapper;
    private static final String CUSTOM_TEMP_DIR = System.getProperty("user.dir") + File.separator + "minio_upload_temp";


    @Async
    public CompletableFuture<Void> processVideoWithThumbnailAsync(
            File videoFile,
            String filePath,
            String bucketName,
            String originalFileName,
            boolean needTranscode) {
        File thumbTempFile = null;
        String coverAccessUrl = null;
        File processedVideoFile = null;
        try {
            // 生成视频封面
            String coverFileName = generateThumbFileName(originalFileName, "video_cover");
            thumbTempFile = createCustomTempFile("video_cover_", "jpg");
            generateVideoCover(videoFile.getAbsolutePath(), thumbTempFile);
            coverAccessUrl = uploadThumbToMinIO(thumbTempFile, coverFileName);

            System.out.println("视频封面已上传至cover桶：{}"+coverFileName);
// ========== 新增：将封面路径赋值到filePathMapping ==========
//            if (coverAccessUrl != null) {
//                filePathMapping.setCoverPath(coverAccessUrl);
//                // 可选：如果需要立即更新数据库，可调用update方法
////                 filePathMappingService.updateFilePathMapping(filePathMapping);
////                filePathMappingMapper.updateFilePathMapping(filePathMapping);
//            }
            processedVideoFile = videoFile;

            // 如果需要转码，则执行转码
            if (needTranscode) {
                File tempOutputFile = createCustomTempFile("video_h264_output_", "mp4");
                transcodeToH264(videoFile.getAbsolutePath(), tempOutputFile.getAbsolutePath());
                processedVideoFile = tempOutputFile;

                // 调整输出路径后缀为mp4
                filePath = adjustOutputFilePath(filePath, "mp4");
            }

            // 上传处理后的视频文件
            uploadProcessedVideo(processedVideoFile, filePath, bucketName);

            System.out.println("视频文件已上传：{}"+filePath);


        } catch (Exception e) {
            System.err.println("异步处理视频文件失败：" + e.getMessage());
            e.printStackTrace();
        } finally {
            // ========== 优化：确保临时文件必清理 ==========
            // 清理临时文件（移到finally块，避免异常时未清理）
            try {
                deleteTempFile(thumbTempFile);
                if (needTranscode) {
                    deleteTempFile(processedVideoFile);
                }
            } catch (Exception e) {
                System.err.println("清理视频临时文件失败：" + e.getMessage());
            }
        }

        return CompletableFuture.completedFuture(null);
    }

    @Async
    public CompletableFuture<Void> processImageThumbnailAsync(
            MultipartFile imageFile,
            String originalFileName,
            String coverBucketName) {
        String coverAccessUrl = null;
        File thumbTempFile = null; // 提前声明，方便finally清理
        try {
            // 生成图片缩略图
            String thumbFileName = generateThumbFileName(originalFileName, "image_thumb");
            thumbTempFile = createCustomTempFile("image_thumb_", getFileSuffix(originalFileName));

            try (InputStream imageInputStream = imageFile.getInputStream()) {
                generateImageThumbnail(imageInputStream, thumbTempFile);
            }

            // 上传缩略图至cover桶
            coverAccessUrl = uploadThumbToMinIO(thumbTempFile, thumbFileName);

            System.out.println("图片缩略图已上传至cover桶：{}"+thumbFileName);

            // ========== 新增：将封面路径赋值到filePathMapping ==========
//            if (coverAccessUrl != null) {
//                filePathMapping.setCoverPath(coverAccessUrl);
//                // 可选：如果需要立即更新数据库，可调用update方法
////                 filePathMappingService.updateFilePathMapping(filePathMapping);
////                filePathMappingMapper.updateFilePathMapping(filePathMapping);
//            }

        } catch (Exception e) {
            System.err.println("异步处理图片缩略图失败：" + e.getMessage());
            e.printStackTrace();
        } finally {
            // ========== 优化：确保临时文件必清理 ==========
            try {
                if (thumbTempFile != null) {
                    deleteTempFile(thumbTempFile);
                }
            } catch (Exception e) {
                System.err.println("清理图片临时文件失败：" + e.getMessage());
            }
        }

        return CompletableFuture.completedFuture(null);
    }

    // 以下是从原服务中提取的方法，保持功能一致

    private String generateThumbFileName(String originalFileName, String type) {
        String fileNamePrefix = originalFileName.substring(0, originalFileName.lastIndexOf("."));
        String suffix = type.equals("image_thumb") ? getFileSuffix(originalFileName) : "jpg";
        return fileNamePrefix + "." + suffix;
    }

    private void generateImageThumbnail(InputStream imageInputStream, File targetFile) throws IOException {
        Thumbnails.of(imageInputStream)
                .size(320, 180) // 使用相同的缩略图尺寸
                .keepAspectRatio(true)
                .outputQuality(0.8f)
                .outputFormat(getFileSuffix(targetFile.getName()))
                .toFile(targetFile);
    }

    private void generateVideoCover(String videoPath, File coverFile) throws Exception {
        FFmpegFrameGrabber grabber = null;
        Java2DFrameConverter converter = new Java2DFrameConverter();
        try {
            grabber = new FFmpegFrameGrabber(videoPath);
            grabber.start();

            Frame frame = grabber.grabImage();
            if (frame == null) {
                throw new RuntimeException("视频无有效帧，无法生成封面");
            }

            BufferedImage bufferedImage = converter.convert(frame);
            ImageIO.write(bufferedImage, "jpg", coverFile);

        } finally {
            if (grabber != null) {
                grabber.stop();
                grabber.release();
            }
        }
    }

    private String uploadThumbToMinIO(File thumbFile, String thumbFileName) throws Exception {
        try (FileInputStream thumbInputStream = new FileInputStream(thumbFile)) {
            long thumbFileSize = thumbFile.length();

            PutObjectArgs.Builder thumbPutBuilder = PutObjectArgs.builder()
                    .bucket(coverBucketName)
                    .object(thumbFileName)
                    .contentType(getThumbContentType(thumbFileName));

            if (thumbFileSize > 5 * 1024 * 1024L) { // MINIO_MIN_PART_SIZE
                thumbPutBuilder.stream(thumbInputStream, thumbFileSize, 5 * 1024 * 1024L);
            } else {
                thumbPutBuilder.stream(thumbInputStream, thumbFileSize, -1);
            }

            minioClient.putObject(thumbPutBuilder.build());

            String thumbAccessUrl = "http://172.16.133.149:9000/" + coverBucketName + "/" + thumbFileName;
            return thumbAccessUrl;
        }
    }

    private void uploadProcessedVideo(File processedVideoFile, String filePath, String bucketName) throws Exception {
        try (FileInputStream videoInputStream = new FileInputStream(processedVideoFile)) {
            long videoFileSize = processedVideoFile.length();

            PutObjectArgs.Builder videoPutBuilder = PutObjectArgs.builder()
                    .bucket(bucketName)
                    .object(filePath)
                    .contentType("video/mp4");

            if (videoFileSize > 5 * 1024 * 1024L) { // MINIO_MIN_PART_SIZE
                videoPutBuilder.stream(videoInputStream, videoFileSize, 5 * 1024 * 1024L);
            } else {
                videoPutBuilder.stream(videoInputStream, videoFileSize, -1);
            }

            minioClient.putObject(videoPutBuilder.build());
        }
    }

    private String getThumbContentType(String fileName) {
        String suffix = getFileSuffix(fileName).toLowerCase();
        if (suffix.equals("jpg") || suffix.equals("jpeg")) {
            return "image/jpeg";
        } else if (suffix.equals("png")) {
            return "image/png";
        } else if (suffix.equals("gif")) {
            return "image/gif";
        } else if (suffix.equals("webp")) {
            return "image/webp";
        } else {
            return "application/octet-stream";
        }
    }

    private String getFileSuffix(String fileName) {
        if (fileName == null || !fileName.contains(".")) {
            return "";
        }
        return fileName.substring(fileName.lastIndexOf(".") + 1);
    }

    private String adjustOutputFilePath(String originalPath, String targetSuffix) {
        if (originalPath == null || originalPath.isEmpty()) {
            return "video/" + System.currentTimeMillis() + "." + targetSuffix;
        }
        int lastDotIndex = originalPath.lastIndexOf(".");
        if (lastDotIndex != -1) {
            return originalPath.substring(0, lastDotIndex + 1) + targetSuffix;
        } else {
            return originalPath + "." + targetSuffix;
        }
    }

    private File createCustomTempFile(String prefix, String suffix) throws IOException {
        if (suffix == null || suffix.trim().isEmpty()) {
            suffix = "tmp";
        }
        File tempFile = File.createTempFile(prefix, "." + suffix, new File(CUSTOM_TEMP_DIR));
        tempFile.deleteOnExit();
        return tempFile;
    }

    private void deleteTempFile(File tempFile) {
        if (tempFile != null && tempFile.exists()) {
            boolean deleted = tempFile.delete();
            if (deleted) {
//                log.info("临时文件已删除：{}", tempFile.getAbsolutePath());
            } else {
                tempFile.deleteOnExit();
//                log.warn("临时文件删除失败，已标记JVM退出时清理：{}", tempFile.getAbsolutePath());
            }
        }
    }

    private void transcodeToH264(String inputPath, String outputPath) throws Exception {
        FFmpegFrameGrabber grabber = null;
        FFmpegFrameRecorder recorder = null;

        try {
            grabber = new FFmpegFrameGrabber(inputPath);
            grabber.start();

            recorder = new FFmpegFrameRecorder(outputPath,
                    grabber.getImageWidth(),
                    grabber.getImageHeight(),
                    grabber.getAudioChannels());

            recorder.setVideoCodec(avcodec.AV_CODEC_ID_H264);
            recorder.setVideoBitrate(6000000);
            recorder.setFrameRate(grabber.getFrameRate());
            recorder.setPixelFormat(avutil.AV_PIX_FMT_YUV420P);
            recorder.setAudioCodec(avcodec.AV_CODEC_ID_AAC);
            recorder.setAudioBitrate(128000);
            recorder.setSampleRate(grabber.getSampleRate());

            recorder.setOption("preset", "medium");
            recorder.setOption("crf", "23");
            recorder.setOption("tune", "zerolatency");
            recorder.setOption("profile:v", "main");

            recorder.start();

            Frame frame;
            int frameCount = 0;
            while ((frame = grabber.grab()) != null) {
                recorder.record(frame);
                frameCount++;
                if (frameCount % 100 == 0) {
                    System.out.println("转码进度：已处理{}帧"+ frameCount);
                }
            }

        } finally {
            if (recorder != null) {
                try {
                    recorder.stop();
                    recorder.release();
                } catch (Exception e) {
                    System.out.println("关闭recorder失败：{}"+e.getMessage());
                }
            }
            if (grabber != null) {
                try {
                    grabber.stop();
                    grabber.release();
                } catch (Exception e) {
                    System.out.println("关闭grabber失败：{}"+e.getMessage());
                }
            }
        }
    }
}
