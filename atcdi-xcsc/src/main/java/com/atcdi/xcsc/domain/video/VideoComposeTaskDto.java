package com.atcdi.xcsc.domain.video;

import lombok.Data;

import java.util.Date;

@Data
public class VideoComposeTaskDto {
    private String taskId;
    private String status;
    private Integer progress;
    private String message;
    private String outputUrl;
    private Long outputMaterialId;
    private String errorMessage;
    private Date createTime;
    private Date updateTime;
}
