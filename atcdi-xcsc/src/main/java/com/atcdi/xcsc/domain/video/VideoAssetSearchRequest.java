package com.atcdi.xcsc.domain.video;

import lombok.Data;

import java.util.List;

@Data
public class VideoAssetSearchRequest {
    private Integer topK;
    private List<VideoShotDto> shots;
}
