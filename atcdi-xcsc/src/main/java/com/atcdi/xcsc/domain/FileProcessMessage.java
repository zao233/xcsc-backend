package com.atcdi.xcsc.domain;

import com.atcdi.common.core.domain.entity.SysUser;
import lombok.Data;

import java.io.Serializable;

/**
 * 文件处理异步消息实体
 */
@Data
public class FileProcessMessage implements Serializable {
    private static final long serialVersionUID = 1L;

    // 文件基础信息
    private String originalFilename;
    private String contentType;
    private long fileSize;
    private String folderPath;
    private String folderId;
    private String eventTime;
    private String createBy;

    /**
     * 发送消息时携带的当前用户信息（快照）。
     *
     * 注意：Consumer侧无法从SecurityContext里拿到当前请求用户，因此需要随消息传递。
     */
    private SysUser loginUser;

    // 临时文件路径（替代直接传输MultipartFile）
    private String tempFilePath;

    // 数据库记录ID（用于更新处理状态）
    private long fileMappingId;
}