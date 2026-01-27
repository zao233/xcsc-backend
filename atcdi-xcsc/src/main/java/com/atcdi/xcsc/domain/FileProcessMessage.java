package com.atcdi.xcsc.domain;

import lombok.Data;
import org.springframework.web.multipart.MultipartFile;

import java.io.Serializable;

/**
 * 文件处理异步消息实体
 */
@Data
public class FileProcessMessage  implements Serializable {
    private static final long serialVersionUID = 1L;

    // 文件基础信息
    private String originalFilename;
    private String contentType;
    private long fileSize;
    private String folderPath;
    private String folderId;
    private String eventTime;
    private String createBy;

    // 临时文件路径（替代直接传输MultipartFile）
    private String tempFilePath;

    // 数据库记录ID（用于更新处理状态）
    private long fileMappingId;
}