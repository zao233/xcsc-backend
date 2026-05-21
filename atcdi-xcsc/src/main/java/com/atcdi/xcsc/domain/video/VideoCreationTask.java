package com.atcdi.xcsc.domain.video;

import com.atcdi.common.core.domain.BaseEntity;
import lombok.Data;

@Data
public class VideoCreationTask extends BaseEntity {
    private Long id;
    private String taskId;
    private String title;
    private String status;
    private Integer progress;
    private String message;
    private String requestJson;
    private Integer shotCount;
    private String resolution;
    private String outputUrl;
    private String outputBucket;
    private String outputObject;
    private Long outputMaterialId;
    private String errorMessage;
}
