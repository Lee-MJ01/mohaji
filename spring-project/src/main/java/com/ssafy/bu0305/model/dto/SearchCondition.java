package com.ssafy.bu0305.model.dto;

import lombok.Data;

/** 관광지 검색 조건 (null 인 조건은 WHERE 에서 빠진다) */
@Data
public class SearchCondition {
    /** AI 도구 전용 정렬 : 이미지 있음 → 인기 → 날짜 고정 씨앗 */
    public static final String SORT_AI = "ai";
    /** 사용자 목록 정렬 : 인기순(사진·계획 수) / 가나다순 / 거리순 */
    public static final String SORT_POPULAR = "popular";
    public static final String SORT_NAME = "name";
    public static final String SORT_DISTANCE = "distance";
    public static final String SORT_RELEVANCE = "relevance";

    private Integer sidoCode;
    /** 편집기의 계획 지역 우선순위. 검색 범위를 제한하지 않는다. */
    private Integer preferredSidoCode;
    private Integer gugunCode;
    private Integer contentTypeId;
    private String keyword;
    /** LIKE 이스케이프 전 원본 키워드 (이름 일치 우선 정렬에 쓴다) */
    private String rawKeyword;
    /** 가까운 순 정렬 기준 (선택). 없으면 사진 있는 곳 먼저·번호순 */
    private Double nearLat;
    private Double nearLng;
    private Double minLat;
    private Double maxLat;
    private Double minLng;
    private Double maxLng;
    /** 정렬 모드 (목록 API: popular / name / distance, 내부 전용: ai) */
    private String sort;
    /** AI 정렬용 일자 고정 씨앗 */
    private Integer seed;
    private int page = 1;
    private int size = 12;

    /** AI 도구에서 키워드 없이 검색할 때만 인기·씨앗 정렬을 쓴다 */
    public boolean isAiSeedSort() {
        return SORT_AI.equals(sort) && (keyword == null || keyword.isBlank());
    }

    public boolean isPopularSort() {
        return SORT_POPULAR.equals(sort);
    }

    public boolean isNameSort() {
        return SORT_NAME.equals(sort);
    }

    public boolean isDistanceSort() {
        return SORT_DISTANCE.equals(sort);
    }

    public boolean isRelevanceSort() {
        return SORT_RELEVANCE.equals(sort);
    }

    public String getEffectiveRawKeyword() {
        return rawKeyword != null ? rawKeyword : keyword;
    }

    public int getEffectiveSeed() {
        return seed == null ? 1 : seed;
    }

    /** LIMIT 시작 위치 */
    public long getOffset() {
        return (Math.max(page, 1) - 1L) * size;
    }

    /** 지도 범위가 너무 넓거나 올바르지 않으면 범위 조건을 빼고 찾는다 */
    public boolean isBounded() {
        return validSpan(minLat, maxLat, 90) && validSpan(minLng, maxLng, 180);
    }

    private static boolean validSpan(Double min, Double max, int limit) {
        return min != null && max != null && min >= -limit && max <= limit && min <= max && max - min <= 6;
    }
}
