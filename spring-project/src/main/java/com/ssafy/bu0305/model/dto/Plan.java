package com.ssafy.bu0305.model.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

import lombok.Data;

/** 여행 계획 (F104). isPublic 은 래퍼 Boolean : 원시 boolean 이면 JSON 키가 public 이 된다 */
@Data
public class Plan {
    private Integer planId;
    private String userId;
    private String userName;
    private String title;
    private LocalDate startDate;
    private LocalDate endDate;
    private Integer budget;
    private String memo;
    private Boolean isPublic;
    /** 공개 조회수 / 참여 조회수 */
    private int hit;
    private int engagedHit;

    // 목록용 요약 (조인·집계)
    private int itemCount;
    private int totalCost;
    private String thumbnail;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
