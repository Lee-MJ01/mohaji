package com.ssafy.bu0305.ai.itinerary;

import java.io.Serializable;

/** 일정 대상 지역 범위. 범위에 따라 하루 이동 한도가 달라진다. */
public record RegionScope(int sidoCode, Integer gugunCode, String name, Kind kind) implements Serializable {

    public enum Kind { GUGUN, METRO_CITY, PROVINCE }

    /** 하루 이동 한도(km, 직선거리 합) */
    public double dailyLimitKm() {
        return switch (kind) {
            case GUGUN -> 40;
            case METRO_CITY -> 60;
            case PROVINCE -> 120;
        };
    }
}
