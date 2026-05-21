package com.atcdi.xcsc.mapper;

import com.atcdi.xcsc.domain.video.VideoCreationResult;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface VideoCreationResultMapper {
    int insertVideoCreationResult(VideoCreationResult result);

    VideoCreationResult selectVideoCreationResultById(Long id);

    VideoCreationResult selectVideoCreationResultByTaskId(String taskId);
}
