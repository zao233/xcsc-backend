package com.atcdi.xcsc.domain.video;

import lombok.Data;

import java.util.List;

@Data
public class VideoComposeRequest {
    private String title;
    private String resolution;
    private String outputFolderId;
    private List<VideoComposeShotRequest> shots;
}
