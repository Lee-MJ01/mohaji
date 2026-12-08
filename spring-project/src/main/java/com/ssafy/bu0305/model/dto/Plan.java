package com.ssafy.bu0305.model.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;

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
    /** 기본 이동 수단 (TravelMode) · 가까운 구간은 도보 */
    private String defaultMode;
    private Boolean autoWalk;
    /** 하루 일정 시작 시각 (기본 09:00) */
    private LocalTime dayStart;
    /** Day 별 출발 시각 (DB day_starts, "10:00,,08:30") — 응답은 dayStarts 배열 (16_day_plan.sql) */
    @JsonIgnore
    private String dayStartsCsv;
    /** 출발지·귀가지 (DB JSON — 응답은 origin·returnTo 객체, 18_plan_endpoints.sql) */
    @JsonIgnore
    private String originJson;
    @JsonIgnore
    private String returnToJson;
    /** 귀가 SAME(출발지로) · PLACE(returnTo 로) · NONE(편도) */
    private String returnMode;
    /** 마지막 장소 → 귀가지(같은 지역) 이동 수단·고른 경로 JSON, null = 자동 (21_return_leg.sql) */
    private String returnLegMode;
    private String returnLegChoice;
    /** 공개 조회수 / 참여 조회수 */
    private int hit;
    private int engagedHit;
    private int likeCount;
    private boolean featured;
    private String featuredNote;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Boolean likedByMe;

    // 목록용 요약 (조인·집계)
    private int itemCount;
    private int totalCost;
    private String thumbnail;
    private String sidoName;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public CustomPlace getOrigin() {
        return PlaceJson.read(originJson);
    }

    public CustomPlace getReturnTo() {
        return PlaceJson.read(returnToJson);
    }

    /** Day 별 출발 시각 ["10:00", null, …] (null = dayStart 그대로), 없으면 빈 배열 */
    public List<String> getDayStarts() {
        return DayStarts.fromCsv(dayStartsCsv);
    }
}
