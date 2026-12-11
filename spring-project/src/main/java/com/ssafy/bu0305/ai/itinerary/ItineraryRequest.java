package com.ssafy.bu0305.ai.itinerary;

import java.util.List;

/** 일정 만들기 도구 인자 (날짜는 "12/20", "2026-12-20" 등 문자열). places 는 사용자가 꼭 넣어 달라고 한 장소 이름 */
public record ItineraryRequest(String region, String startDate, String endDate, Integer people, String companions,
        String style, String baseDraftId, String refineNote, List<String> places, Integer nights, String transport) {
    public ItineraryRequest(String region, String startDate, String endDate, Integer people, String companions,
            String style, String baseDraftId, String refineNote, List<String> places, Integer nights) {
        this(region, startDate, endDate, people, companions, style, baseDraftId, refineNote, places, nights, null);
    }
}
