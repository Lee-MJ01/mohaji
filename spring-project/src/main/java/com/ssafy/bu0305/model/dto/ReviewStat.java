package com.ssafy.bu0305.model.dto;

import lombok.Data;

/** 장소 하나의 후기 집계 : count = 후기 글 수, ratedCount·avgRating 은 별점 남긴 글만, r1~r5 = 별점별 글 수 */
@Data
public class ReviewStat {
    private int attractionNo;
    private int count;
    private int ratedCount;
    private Double avgRating;
    private int r1;
    private int r2;
    private int r3;
    private int r4;
    private int r5;
}
