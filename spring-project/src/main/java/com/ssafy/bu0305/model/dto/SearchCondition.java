package com.ssafy.bu0305.model.dto;

import lombok.Data;

/** 관광지 검색 조건 (null 인 조건은 WHERE 에서 빠진다) */
@Data
public class SearchCondition {
    /** AI 도구 전용 정렬 : 이미지 있음 → 인기 → 날짜 고정 씨앗 */
    public static final String SORT_AI = "ai";

    private Integer sidoCode;
    private Integer gugunCode;
    private Integer contentTypeId;
    private String keyword;
    /** 가까운 순 정렬 기준 (선택). 없으면 사진 있는 곳 먼저·번호순 */
    private Double nearLat;
    private Double nearLng;
    private Double minLat;
    private Double maxLat;
    private Double minLng;
    private Double maxLng;
    /** 내부 전용 정렬 모드 (현재 "ai" 만 지원 — 목록 화면 API 에서는 비운다) */
    private String sort;
    /** AI 정렬용 일자 고정 씨앗 */
    private Integer seed;
    private int page = 1;
    private int size = 12;

    /** AI 도구에서 키워드 없이 검색할 때만 인기·씨앗 정렬을 쓴다 */
    public boolean isAiSeedSort() {
        return SORT_AI.equals(sort) && (keyword == null || keyword.isBlank());
    }

    public int getEffectiveSeed() {
        return seed == null ? 1 : seed;
    }

    /** LIMIT 시작 위치 */
    public int getOffset() {
        return (Math.max(page, 1) - 1) * size;
    }

    /** 지도 범위가 너무 넓거나 올바르지 않으면 범위 조건을 빼고 찾는다 */
    public boolean isBounded() {
        return validSpan(minLat, maxLat, 90) && validSpan(minLng, maxLng, 180);
    }

    private static boolean validSpan(Double min, Double max, int limit) {
        return min != null && max != null && min >= -limit && max <= limit && min <= max && max - min <= 6;
    }
}
