package com.ssafy.bu0305.ai.itinerary;

import java.time.LocalDate;
import java.util.List;

/** places·wants·avoid 는 정리된 요청 장소 이름·종류·빼야 할 음식 (최대 5개, 없으면 빈 목록) */
public record NormalizedRequest(RegionScope region, LocalDate start, LocalDate end, int people, String companions,
        String style, List<String> assumptions, String baseDraftId, String refineNote, List<String> places,
        boolean undated, String transport, List<String> wants, List<String> avoid) {

    public NormalizedRequest {
        wants = wants == null ? List.of() : wants;
        avoid = avoid == null ? List.of() : avoid;
    }

    public NormalizedRequest(RegionScope region, LocalDate start, LocalDate end, int people, String companions,
            String style, List<String> assumptions, String baseDraftId, String refineNote, List<String> places,
            boolean undated, String transport) {
        this(region, start, end, people, companions, style, assumptions, baseDraftId, refineNote, places, undated,
                transport, null, null);
    }

    public NormalizedRequest(RegionScope region, LocalDate start, LocalDate end, int people, String companions,
            String style, List<String> assumptions, String baseDraftId, String refineNote, List<String> places,
            boolean undated) {
        this(region, start, end, people, companions, style, assumptions, baseDraftId, refineNote, places, undated, null);
    }
}
