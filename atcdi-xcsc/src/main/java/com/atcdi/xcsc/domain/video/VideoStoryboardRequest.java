package com.atcdi.xcsc.domain.video;

import lombok.Data;

@Data
public class VideoStoryboardRequest {
    private String script;
    private Integer targetShotCount;
    private Integer defaultDuration;
}
