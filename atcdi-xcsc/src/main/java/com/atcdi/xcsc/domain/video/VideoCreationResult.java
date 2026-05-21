package com.atcdi.xcsc.domain.video;

import com.atcdi.common.core.domain.BaseEntity;
import lombok.Data;

@Data
public class VideoCreationResult extends BaseEntity {
    private Long id;
    private String taskId;
    private String title;
    private String fileName;
    private String bucket;
    private String objectName;
    private String url;
    private Long fileSize;
    private String extension;
    private String resolution;
    private Long duration;
    private String outputFolderId;
    private String sourceMaterialIds;
    private String sourceSegmentsJson;
}
