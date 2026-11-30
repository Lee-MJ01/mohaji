package com.ssafy.bu0305.ai.itinerary;

/** 일정 만들기 도구 인자 (날짜는 "12/20", "2026-12-20" 등 문자열) */
public record ItineraryRequest(String region, String startDate, String endDate, Integer people, String companions,
        String style, String baseDraftId, String refineNote) {
}
