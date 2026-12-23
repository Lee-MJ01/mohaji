package com.ssafy.bu0305.ai.itinerary;

import java.io.Serializable;
import java.util.List;

/**
 * 일정 대상 지역 범위. 범위에 따라 하루 이동 한도가 달라진다. 한 시도 안의 여러 구군이면 gugunCode 는 null 이고
 * gugunCodes 에 모두 담는다(이름은 "부산 해운대구·기장군").
 */
public record RegionScope(int sidoCode, Integer gugunCode, String name, Kind kind, List<Integer> gugunCodes)
        implements Serializable {

    public enum Kind { GUGUN, METRO_CITY, PROVINCE }

    static final String GUGUN_JOIN = "·";

    public RegionScope(int sidoCode, Integer gugunCode, String name, Kind kind) {
        this(sidoCode, gugunCode, name, kind, gugunCode == null ? List.of() : List.of(gugunCode));
    }

    /** 하루 이동 한도(km, 직선거리 합) */
    public double dailyLimitKm() {
        return switch (kind) {
            case GUGUN -> 40;
            case METRO_CITY -> 60;
            case PROVINCE -> 120;
        };
    }

    boolean multi() {
        return gugunCodes.size() > 1;
    }

    /** 여러 구군 여행이면 그 구군 안인지. 하나이거나 시도 전체면 조회 조건이 이미 걸러 주므로 항상 true */
    boolean covers(Integer code) {
        return !multi() || gugunCodes.contains(code);
    }

    /** 여러 구군 중 하나의 이름 */
    String gugunName(int code) {
        String[] names = name.substring(name.indexOf(' ') + 1).split(GUGUN_JOIN);
        int i = gugunCodes.indexOf(code);
        return i >= 0 && i < names.length ? names[i] : name;
    }

    /** 같은 도시(시도·구군 범위가 같음)인지 */
    boolean sameArea(RegionScope other) {
        return other != null && sidoCode == other.sidoCode
                && java.util.Objects.equals(gugunCode, other.gugunCode)
                && java.util.Objects.equals(gugunCodes, other.gugunCodes);
    }

    /** 초안 저장용 지역 객체 */
    ItineraryDraft.Region toDraftRegion() {
        return new ItineraryDraft.Region(sidoCode, gugunCode, name, multi() ? gugunCodes : null);
    }
}
