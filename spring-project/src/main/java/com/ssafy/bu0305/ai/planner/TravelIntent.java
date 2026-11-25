package com.ssafy.bu0305.ai.planner;

/** 질문 분석 결과 (LLM 구조화 출력 대상 — 필드는 단순 타입만) */
public record TravelIntent(String region, String keyword, String contentType, boolean useMyRegion,
        boolean wantAttractions, boolean wantWeather, boolean wantChargers, boolean wantNearby, boolean wantNews,
        boolean wantMyPlans) {
}
