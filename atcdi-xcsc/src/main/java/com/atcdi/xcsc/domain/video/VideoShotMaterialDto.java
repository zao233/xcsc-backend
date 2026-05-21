package com.atcdi.xcsc.domain.video;

import lombok.Data;

@Data
public class VideoShotMaterialDto {
    private Long id;
    private String fileName;
    private String minioPath;
    private String coverPath;
    private String fileType;
    private String fileResolution;
    private String fileSize;
    private Double score;
}
