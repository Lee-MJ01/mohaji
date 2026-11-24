package com.ssafy.bu0305.util;

import java.util.Map;

/** sidos.sido_code → 공공데이터 충전소 API 의 zcode(법정동 시도 2자리) */
public final class SidoZcode {

    private static final Map<Integer, String> MAP = Map.ofEntries(
            Map.entry(1, "11"), Map.entry(2, "28"), Map.entry(3, "30"), Map.entry(4, "27"), Map.entry(5, "29"),
            Map.entry(6, "26"), Map.entry(7, "31"), Map.entry(8, "36"), Map.entry(31, "41"), Map.entry(32, "51"),
            Map.entry(33, "43"), Map.entry(34, "44"), Map.entry(35, "47"), Map.entry(36, "48"), Map.entry(37, "52"),
            Map.entry(38, "46"), Map.entry(39, "50"));

    private SidoZcode() {
    }

    /** 모르는 코드면 null */
    public static String of(Integer sidoCode) {
        return sidoCode == null ? null : MAP.get(sidoCode);
    }
}
