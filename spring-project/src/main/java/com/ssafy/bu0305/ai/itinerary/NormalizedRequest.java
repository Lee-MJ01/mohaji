package com.ssafy.bu0305.ai.itinerary;

import java.time.LocalDate;
import java.util.List;

/** places·wants·avoid 는 정리된 요청 장소 이름·종류·빼야 할 음식 (최대 5개, 없으면 빈 목록). dayRegions 는 여러 도시 여행일 때 일차별 범위 */
public record NormalizedRequest(RegionScope region, LocalDate start, LocalDate end, int people, String companions,
        String style, List<String> assumptions, String baseDraftId, String refineNote, List<String> places,
        boolean undated, String transport, List<String> wants, List<String> avoid, List<RegionScope> dayRegions) {

    public NormalizedRequest {
        wants = wants == null ? List.of() : wants;
        avoid = avoid == null ? List.of() : avoid;
        dayRegions = dayRegions == null ? List.of() : List.copyOf(dayRegions);
    }

    /** 서로 다른 시도가 2곳 이상인 여러 도시 여행인지 */
    public boolean multiCity() {
        return dayRegions.stream().map(RegionScope::sidoCode).distinct().count() >= 2;
    }

    public NormalizedRequest(RegionScope region, LocalDate start, LocalDate end, int people, String companions,
            String style, List<String> assumptions, String baseDraftId, String refineNote, List<String> places,
            boolean undated, String transport, List<String> wants, List<String> avoid) {
        this(region, start, end, people, companions, style, assumptions, baseDraftId, refineNote, places, undated,
                transport, wants, avoid, List.of());
    }

    public NormalizedRequest(RegionScope region, LocalDate start, LocalDate end, int people, String companions,
            String style, List<String> assumptions, String baseDraftId, String refineNote, List<String> places,
            boolean undated, String transport) {
        this(region, start, end, people, companions, style, assumptions, baseDraftId, refineNote, places, undated,
                transport, null, null, List.of());
    }

    public NormalizedRequest(RegionScope region, LocalDate start, LocalDate end, int people, String companions,
            String style, List<String> assumptions, String baseDraftId, String refineNote, List<String> places,
            boolean undated) {
        this(region, start, end, people, companions, style, assumptions, baseDraftId, refineNote, places, undated, null);
    }
}
