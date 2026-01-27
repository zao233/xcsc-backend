package com.atcdi.xcsc.domain;


import lombok.Data;

/**
 * 文件异步处理结果
 */
@Data
public class FileProcessResult {
    private boolean success;
    private String message;
    private String fileAccessUrl;
    private String coverAccessUrl;
}