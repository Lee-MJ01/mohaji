package com.ssafy.bu0305.ai.itinerary;

import java.util.List;

/**
 * 일정 만들기 도구 인자 (날짜는 "12/20", "2026-12-20" 등 문자열). places 는 사용자가 꼭 넣어 달라고 한 장소 이름.
 * wants 는 이름이 아니라 종류로 부탁한 곳("애월 카페", "저녁 먹을 데"), avoid 는 빼 달라는 음식 종류("해산물"),
 * rebuild 는 기존 초안을 버리고 처음부터 다시 짤 때만 true
 */
public record ItineraryRequest(String region, String startDate, String endDate, Integer people, String companions,
        String style, String baseDraftId, String refineNote, List<String> places, Integer nights, String transport,
        List<String> wants, List<String> avoid, Boolean rebuild) {

    /** 시작일은 두고 기간만 바꾼다 */
    ItineraryRequest withNights(int nights) {
        return new ItineraryRequest(region, startDate, null, people, companions, style, baseDraftId, refineNote, places,
                nights, transport, wants, avoid, rebuild);
    }

    ItineraryRequest withRegion(String region) {
        return new ItineraryRequest(region, startDate, endDate, people, companions, style, baseDraftId, refineNote, places,
                nights, transport, wants, avoid, rebuild);
    }

    public ItineraryRequest(String region, String startDate, String endDate, Integer people, String companions,
            String style, String baseDraftId, String refineNote, List<String> places, Integer nights, String transport) {
        this(region, startDate, endDate, people, companions, style, baseDraftId, refineNote, places, nights, transport,
                null, null, null);
    }

    public ItineraryRequest(String region, String startDate, String endDate, Integer people, String companions,
            String style, String baseDraftId, String refineNote, List<String> places, Integer nights) {
        this(region, startDate, endDate, people, companions, style, baseDraftId, refineNote, places, nights, null);
    }
}
