package com.atcdi.xcsc.util;

import cn.hutool.core.date.DateUtil;
import cn.hutool.core.util.RuntimeUtil;
import cn.hutool.json.JSONUtil;

import java.io.*;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Map;
import java.util.TimeZone;
import java.util.UUID;

import com.drew.imaging.ImageMetadataReader;
import com.drew.imaging.ImageProcessingException;
import com.drew.metadata.Metadata;
import com.drew.metadata.exif.ExifSubIFDDirectory;
import org.bytedeco.ffmpeg.avutil.AVDictionaryEntry;
import org.bytedeco.ffmpeg.global.avutil;
import org.bytedeco.javacv.FFmpegFrameGrabber;
import org.springframework.web.multipart.MultipartFile;

/**
 * 视频拍摄时间解析工具类（依赖 FFmpeg）
 */
public class CaptureTimeUtil {

    // FFmpeg 路径（根据服务器实际路径调整，本地测试可直接用 "ffprobe"）
    private static final String FFPROBE_PATH = "ffprobe";

    /**
     * 获取图片拍摄时间（适配 MultipartFile 类型）
     * @param multipartFile 上传的图片文件
     * @return 拍摄时间（格式：yyyy-MM-dd HH:mm:ss），无则返回文件最后修改时间
     */
    public static String getImageCaptureTime(MultipartFile multipartFile ,String lastModifiedTime) {
        // 1. 校验 MultipartFile 参数有效性
        if (multipartFile == null || multipartFile.isEmpty()) {
            return null;
        }

        InputStream inputStream = null;
        try {
            // 2. 获取文件输入流（核心修改点）
            inputStream = multipartFile.getInputStream();

            // 3. 读取图片元数据（改用输入流读取）
            Metadata metadata = ImageMetadataReader.readMetadata(inputStream);
            // 获取 Exif 子目录（存储拍摄时间的核心目录）
            ExifSubIFDDirectory directory = metadata.getFirstDirectoryOfType(ExifSubIFDDirectory.class);

            if (directory != null) {
                // 获取原始拍摄时间（DateTimeOriginal，最准确的拍摄时间）
                Date captureDate = directory.getDate(ExifSubIFDDirectory.TAG_DATETIME_ORIGINAL);
                if (captureDate != null) {
                    return DateUtil.format(captureDate, "yyyy-MM-dd HH:mm:ss");
                }
            }

            // 兜底1：获取文件修改时间（若 Exif 无拍摄时间）
            // MultipartFile 无法直接获取 lastModified，这里可以：
            // 方案A：用当前时间（简单）
//            Date modifyDate = new Date();
            // 方案B：若需要真实文件修改时间，可先将 MultipartFile 转成临时 File
            // File tempFile = File.createTempFile("temp_", multipartFile.getOriginalFilename());
            // multipartFile.transferTo(tempFile);
            // Date modifyDate = new Date(tempFile.lastModified());
            // tempFile.deleteOnExit(); // 临时文件用完删除

            return lastModifiedTime;

        } catch (ImageProcessingException | IOException e) {
            System.err.println("解析图片 Exif 失败：" + e.getMessage());
        } finally {
            // 4. 关闭输入流，避免资源泄漏
            if (inputStream != null) {
                try {
                    inputStream.close();
                } catch (IOException e) {
                    System.err.println("关闭文件输入流失败：" + e.getMessage());
                }
            }
        }

        // 最终兜底：返回当前时间（或文件最后修改时间）
        Date lastModified = new Date();
        return DateUtil.format(lastModified, "yyyy-MM-dd HH:mm:ss");
    }


    /**
     * 获取视频拍摄时间（适配 MultipartFile 类型）
     * @param multipartFile 上传的视频文件
     * @return 拍摄时间（格式：yyyy-MM-dd HH:mm:ss），无则返回文件最后修改时间/当前时间
     */
    public static String getVideoShootingTime(MultipartFile multipartFile,String lastModifiedTime) {
        // 1. 校验 MultipartFile 参数合法性
        if (multipartFile == null || multipartFile.isEmpty()) {
            System.err.println("视频文件非法：文件为空或不存在");
            return null;
        }

        FFmpegFrameGrabber grabber = null;
        InputStream inputStream = null;

        try {
            // 2. 获取 MultipartFile 输入流（核心适配点）
            inputStream = multipartFile.getInputStream();

            // 3. 初始化 FFmpeg 抓取器（改用输入流初始化）
            grabber = new FFmpegFrameGrabber(inputStream);
            grabber.start();

            // 4. 保持原有逻辑：获取视频元数据中的 creation_time
            AVDictionaryEntry entry = avutil.av_dict_get(
                    grabber.getFormatContext().metadata(),
                    "creation_time",
                    null,
                    0 // 0 表示精确匹配键名
            );
            String creationTime = entry != null ? entry.value().getString() : null;

            // 5. 解析并格式化拍摄时间（逻辑不变）
            if (creationTime != null && !creationTime.isEmpty()) {
                // FFmpeg 返回的时间格式：2024-05-20T12:30:45.000000Z（UTC 时区）
                SimpleDateFormat inputFormat = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSSSS'Z'");
                inputFormat.setTimeZone(TimeZone.getTimeZone("UTC"));
                Date shootDate = inputFormat.parse(creationTime);

                // 转换为本地时区的常规格式
                SimpleDateFormat outputFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
                outputFormat.setTimeZone(TimeZone.getDefault()); // 系统默认时区（如东八区）
                return outputFormat.format(shootDate);
            }

            // 6. 兜底：无拍摄时间则返回文件相关时间（适配 MultipartFile）
            return lastModifiedTime;

        } catch (Exception e) {
            System.err.println("解析视频拍摄时间失败：" + e.getMessage());
            // 异常时也返回兜底时间
            return lastModifiedTime;
        } finally {
            // 7. 释放资源（关键：避免内存/流泄漏）
            // 先关闭 FFmpegFrameGrabber
            if (grabber != null) {
                try {
                    grabber.stop();
                } catch (Exception e) {
                    System.err.println("关闭 FFmpegFrameGrabber 失败：" + e.getMessage());
                }
            }
            // 再关闭 MultipartFile 输入流
            if (inputStream != null) {
                try {
                    inputStream.close();
                } catch (IOException e) {
                    System.err.println("关闭视频文件输入流失败：" + e.getMessage());
                }
            }
        }
    }


    /**
     * 将MultipartFile转换为临时文件
     */
    public static File createTempFile(MultipartFile multipartFile) throws Exception {
        // 生成唯一临时文件名，避免冲突
        String tempFileName = UUID.randomUUID().toString() + "_" + multipartFile.getOriginalFilename();
        // 临时文件存储路径（可配置为项目临时目录）
        File tempDir = new File(System.getProperty("java.io.tmpdir"));
        if (!tempDir.exists()) {
            tempDir.mkdirs();
        }
        File tempFile = new File(tempDir, tempFileName);

        // 写入文件流
        try (InputStream inputStream = multipartFile.getInputStream();
             OutputStream outputStream = new FileOutputStream(tempFile)) {
            byte[] buffer = new byte[1024];
            int bytesRead;
            while ((bytesRead = inputStream.read(buffer)) != -1) {
                outputStream.write(buffer, 0, bytesRead);
            }
        }
        return tempFile;
    }

}