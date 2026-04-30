package com.atcdi.xcsc.domain.video;

import lombok.Data;

@Data
public class VideoComposeShotRequest {
    private Integer shotNo;
    private String text;
    private Long materialId;
    private Integer duration;
}
