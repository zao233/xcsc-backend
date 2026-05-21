package com.atcdi.xcsc.domain.video;

import lombok.Data;

import java.util.List;

@Data
public class VideoAssetSearchRequest {
    private Integer topK;
    /**
     * keyword: AI提取标签 + 数据库字段关键词匹配；milvus: 素材AI检索/Milvus匹配
     */
    private String searchMode;
    private List<VideoShotDto> shots;
}
