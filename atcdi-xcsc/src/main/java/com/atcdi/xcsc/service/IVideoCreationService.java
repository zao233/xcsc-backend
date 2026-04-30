package com.atcdi.xcsc.service;

import com.atcdi.xcsc.domain.video.VideoAssetSearchRequest;
import com.atcdi.xcsc.domain.video.VideoShotDto;
import com.atcdi.xcsc.domain.video.VideoStoryboardRequest;

import java.util.List;

public interface IVideoCreationService {
    List<VideoShotDto> generateStoryboard(VideoStoryboardRequest request);

    List<VideoShotDto> searchAssets(VideoAssetSearchRequest request);
}
