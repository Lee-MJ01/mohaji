package com.ssafy.bu0305.ai.itinerary;

import java.time.LocalDate;
import java.util.List;

/** places 는 정리된 요청 장소 이름 (최대 5개, 없으면 빈 목록) */
public record NormalizedRequest(RegionScope region, LocalDate start, LocalDate end, int people, String companions,
        String style, List<String> assumptions, String baseDraftId, String refineNote, List<String> places,
        boolean undated, String transport) {
    public NormalizedRequest(RegionScope region, LocalDate start, LocalDate end, int people, String companions,
            String style, List<String> assumptions, String baseDraftId, String refineNote, List<String> places,
            boolean undated) {
        this(region, start, end, people, companions, style, assumptions, baseDraftId, refineNote, places, undated, null);
    }
}
