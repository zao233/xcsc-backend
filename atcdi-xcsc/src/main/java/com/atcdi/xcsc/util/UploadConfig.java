package com.atcdi.xcsc.util;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import jakarta.annotation.PostConstruct;

import java.io.*;

/**
 * 上传配置类：定义目录、跨域、分块大小等
 */
@Configuration
public class UploadConfig implements WebMvcConfigurer {

    // 分块大小（与前端一致：16MB）
    public static final long CHUNK_SIZE = 16 * 1024 * 1024;

    // 临时分块存储目录（可通过配置文件覆盖）
    @Value("${upload.temp.dir:/temp_uploads}")
    private String tempUploadDir;

    // 最终文件存储目录（可通过配置文件覆盖）
    @Value("${upload.final.dir:/uploads}")
    private String finalUploadDir;

    // 初始化目录
    @PostConstruct
    public void initDir() {
        File tempDir = new File(tempUploadDir);
        File finalDir = new File(finalUploadDir);
        if (!tempDir.exists()) {
            tempDir.mkdirs();
        }
        if (!finalDir.exists()) {
            finalDir.mkdirs();
        }
    }

    // Getter方法
    public String getTempUploadDir() {
        return tempUploadDir;
    }

    public String getFinalUploadDir() {
        return finalUploadDir;
    }

    /**
     * 安全地保存MultipartFile到指定路径（替代transferTo）
     * @param file 上传的文件
     * @param destFile 目标文件
     * @throws IOException 写入失败时抛出
     */
    public static void saveFile(MultipartFile file, File destFile) throws IOException {
        // 1. 强制创建父目录（多级）
        File parentDir = destFile.getParentFile();
        if (!parentDir.exists()) {
            boolean created = parentDir.mkdirs();
            if (!created) {
                throw new IOException("创建目录失败：" + parentDir.getAbsolutePath());
            }
            // 二次验证目录是否真的存在
            if (!parentDir.exists()) {
                throw new IOException("目录创建后仍不存在：" + parentDir.getAbsolutePath());
            }
        }

        // 2. 若目标文件已存在，先删除（避免覆盖失败）
        if (destFile.exists()) {
            boolean deleted = destFile.delete();
            if (!deleted) {
                throw new IOException("删除已存在的分块文件失败：" + destFile.getAbsolutePath());
            }
        }

        // 3. 手动创建空文件（关键：避免流写入时文件不存在）
        boolean newFileCreated = destFile.createNewFile();
        if (!newFileCreated) {
            throw new IOException("创建空分块文件失败：" + destFile.getAbsolutePath());
        }

        // 4. 使用缓冲流写入（最可靠的方式）
        try (InputStream is = file.getInputStream();
             BufferedInputStream bis = new BufferedInputStream(is);
             FileOutputStream fos = new FileOutputStream(destFile);
             BufferedOutputStream bos = new BufferedOutputStream(fos)) {

            byte[] buffer = new byte[8192]; // 8KB缓冲区
            int bytesRead;
            while ((bytesRead = bis.read(buffer)) != -1) {
                bos.write(buffer, 0, bytesRead);
            }
            bos.flush(); // 强制刷出缓冲区数据
        } catch (Exception e) {
            // 写入失败时清理空文件
            if (destFile.exists()) {
                destFile.delete();
            }
            throw new IOException("写入分块文件失败：" + e.getMessage(), e);
        }
    }

    /**
     * 验证路径是否可写（排障用）
     * @param dir 目录路径
     * @return 可写返回true，否则false
     */
    public static boolean isDirectoryWritable(String dir) {
        File testDir = new File(dir);
        // 1. 检查目录是否存在
        if (!testDir.exists()) {
            return false;
        }
        // 2. 创建临时文件测试写入权限
        File testFile = new File(testDir, "test_write_permission_" + System.currentTimeMillis() + ".tmp");
        try {
            boolean created = testFile.createNewFile();
            if (created) {
                testFile.delete();
                return true;
            }
            return false;
        } catch (Exception e) {
            return false;
        }
    }
}