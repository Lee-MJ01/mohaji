package com.ssafy.bu0305.ai.resource.dto;

import java.util.List;

import com.ssafy.bu0305.model.dto.DailyWeather;
import com.ssafy.bu0305.model.dto.WeatherResponse;

/** 날씨 예보 : 키가 없으면 available=false + 안내 문구 */
public record WeatherInfo(boolean available, String message, List<DailyWeather> days) {

    public static WeatherInfo from(WeatherResponse r) {
        return new WeatherInfo(r.available(), r.message(), r.days());
    }
}
