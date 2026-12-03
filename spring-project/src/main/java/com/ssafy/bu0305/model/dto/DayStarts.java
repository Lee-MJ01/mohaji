package com.ssafy.bu0305.model.dto;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Day 별 출발 시각 ↔ DB 문자열 (plans.day_starts, 16_day_plan.sql).
 * 저장은 "HH:mm" 을 쉼표로 이은 값 — 빈 칸 = 계획의 하루 시작(day_start) 그대로. 예) ["10:00", null, "08:30"] ↔ "10:00,,08:30"
 */
public final class DayStarts {

    private static final Pattern HHMM = Pattern.compile("([01]\\d|2[0-3]):[0-5]\\d");

    private DayStarts() {
    }

    /** 올바른 "HH:mm" 인지 ("HH:mm:ss" 는 앞 5자만 본다) */
    public static String normalize(String v) {
        if (v == null || v.isBlank()) {
            return null;
        }
        String s = v.trim();
        if (s.length() == 8 && s.charAt(5) == ':') {
            s = s.substring(0, 5);
        }
        return HHMM.matcher(s).matches() ? s : "";
    }

    /** 목록 → DB 문자열. 끝의 빈 칸은 자르고, 모두 비면 null */
    public static String toCsv(List<String> list) {
        if (list == null) {
            return null;
        }
        int last = -1;
        for (int i = 0; i < list.size(); i++) {
            if (normalize(list.get(i)) != null) {
                last = i;
            }
        }
        if (last < 0) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i <= last; i++) {
            if (i > 0) {
                sb.append(',');
            }
            String v = normalize(list.get(i));
            if (v != null) {
                sb.append(v);
            }
        }
        return sb.toString();
    }

    /** DB 문자열 → 목록 (빈 칸·잘못된 값은 null) */
    public static List<String> fromCsv(String csv) {
        List<String> out = new ArrayList<>();
        if (csv == null || csv.isBlank()) {
            return out;
        }
        for (String part : csv.split(",", -1)) {
            String v = normalize(part);
            out.add(v == null || v.isEmpty() ? null : v);
        }
        return out;
    }
}
