package com.atcdi.xcsc.mapper;

import com.atcdi.xcsc.domain.video.VideoCreationTask;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface VideoCreationTaskMapper {
    int insertVideoCreationTask(VideoCreationTask task);

    VideoCreationTask selectVideoCreationTaskByTaskId(String taskId);

    int updateVideoCreationTask(VideoCreationTask task);

    int markStaleRunningTasksFailed(@Param("message") String message);
}
