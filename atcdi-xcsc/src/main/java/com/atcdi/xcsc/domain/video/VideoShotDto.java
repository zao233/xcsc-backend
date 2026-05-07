package com.atcdi.xcsc.domain.video;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class VideoShotDto {
    private Integer shotNo;
    private String text;
    private String visualDescription;
    private List<String> tags = new ArrayList<>();
    private Long selectedMaterialId;
    private List<VideoShotMaterialDto> candidates = new ArrayList<>();
}
