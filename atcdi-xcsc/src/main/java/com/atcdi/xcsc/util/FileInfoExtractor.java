package com.atcdi.xcsc.util;

import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.Date;

@Component
public class FileInfoExtractor {

    // 格式化文件大小为MB
    public double getFileSizeInMB(MultipartFile file) {
        if (file.isEmpty()) {
            return 0;
        }
        // 1MB = 1024 * 1024 bytes
        double sizeInMB = file.getSize() / (1024.0 * 1024.0);
        DecimalFormat df = new DecimalFormat("#.##");
        return Double.parseDouble(df.format(sizeInMB));
    }

    // 获取文件创建时间（需要先保存文件到本地）
    public String getFileCreationTime(MultipartFile file) {
        if (file.isEmpty()) {
            return null;
        }
        // 保存文件到临时目录
        String originalFilename = file.getOriginalFilename();
        // 获取类加载器的资源目录
        String resourcePath = getClass().getClassLoader().getResource("").getPath();
        // 通常需要向上两级才能到达项目根目录
        File rootDir = new File(resourcePath).getParentFile().getParentFile();
        String absolutePath = rootDir.getAbsolutePath();

        File tempFile = new File(absolutePath + File.separator + originalFilename);

        // 获取文件属性
        Path filePath = tempFile.toPath();
        BasicFileAttributes attributes;
        try {
            file.transferTo(tempFile);
            attributes = Files.readAttributes(filePath, BasicFileAttributes.class);

        } catch (IOException e) {
            throw new RuntimeException(e);
        }

        // 格式化日期
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        return sdf.format(new Date(attributes.creationTime().toMillis()));
    }

    // 获取文件类型
    public String getFileType(MultipartFile file) {
        if (file.isEmpty()) {
            return null;
        }

        String originalFilename = file.getOriginalFilename();
        if (originalFilename != null && originalFilename.contains(".")) {
            return originalFilename.substring(originalFilename.lastIndexOf(".") + 1).toLowerCase();
        }

        // 或者使用contentType
        String contentType = file.getContentType();
        return contentType != null ? contentType : "unknown";
    }

    // 获取图片分辨率（宽x高）
    public String getImageResolution(MultipartFile file) {
        if (file.isEmpty()) {
            return null;
        }

        // 检查是否为图片类型
        String contentType = file.getContentType();
        if (contentType == null || !contentType.startsWith("image/")) {
            return "Not an image file";
        }

        try {
            BufferedImage image = ImageIO.read(file.getInputStream());
            if (image != null) {
                int width = image.getWidth();
                int height = image.getHeight();
                return width + "x" + height;
            }
        } catch (IOException e) {
            e.printStackTrace();
        }

        return "Unknown resolution";
    }

}

