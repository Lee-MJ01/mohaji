package com.ssafy.bu0305.model.dto;

import java.util.List;

/** 날씨 응답 : 키가 없으면 available=false + 안내 메시지, 화면은 안내 문구만 보여 준다 */
public record WeatherResponse(boolean available, String message, List<DailyWeather> days) {

    public static WeatherResponse unavailable(String message) {
        return new WeatherResponse(false, message, List.of());
    }

    public static WeatherResponse of(List<DailyWeather> days) {
        return new WeatherResponse(true, null, days);
    }
}
