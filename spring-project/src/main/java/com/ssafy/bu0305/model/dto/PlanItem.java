package com.ssafy.bu0305.model.dto;

import java.time.LocalTime;

import lombok.Data;

/** 여행 계획의 장소 한 곳 (Day 별 순서 seq) */
@Data
public class PlanItem {
    private Integer itemId;
    private Integer planId;
    private int dayNo;
    private int seq;
    private int attractionNo;
    private LocalTime visitTime;
    private Integer cost;
    private String memo;

    // 조인 컬럼 (attractions + sidos)
    private String title;
    private String firstImage1;
    private Double latitude;
    private Double longitude;
    private Integer contentTypeId;
    private String sidoName;
}
