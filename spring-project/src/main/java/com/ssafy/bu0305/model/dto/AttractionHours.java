package com.ssafy.bu0305.model.dto;

import java.util.List;

/** 화면에 내려 주는 관광지 영업시간·휴무일·브레이크타임 정보 (F4·D6) */
public record AttractionHours(
        int attractionNo,
        String openHours,
        String restDate,
        String breakTime,
        List<String> closedDays,
        boolean available) {

    public static AttractionHours unavailable(int attractionNo) {
        return new AttractionHours(attractionNo, null, null, null, List.of(), false);
    }
}
