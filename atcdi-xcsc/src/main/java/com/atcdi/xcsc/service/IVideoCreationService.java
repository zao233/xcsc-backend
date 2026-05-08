package com.atcdi.xcsc.service;

import com.atcdi.xcsc.domain.video.VideoAssetSearchRequest;
import com.atcdi.xcsc.domain.video.VideoComposeRequest;
import com.atcdi.xcsc.domain.video.VideoComposeTaskDto;
import com.atcdi.xcsc.domain.video.VideoCreationResult;
import com.atcdi.xcsc.domain.video.VideoShotDto;
import com.atcdi.xcsc.domain.video.VideoStoryboardRequest;

import java.util.List;

public interface IVideoCreationService {
    List<VideoShotDto> generateStoryboard(VideoStoryboardRequest request);

    List<String> extractTags(VideoShotDto shot);

    List<VideoShotDto> searchAssets(VideoAssetSearchRequest request);

    VideoComposeTaskDto composeVideo(VideoComposeRequest request);

    VideoComposeTaskDto getComposeTask(String taskId);

    VideoCreationResult getComposeResult(Long id);
}
