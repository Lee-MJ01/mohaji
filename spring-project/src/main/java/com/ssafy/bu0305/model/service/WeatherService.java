package com.ssafy.bu0305.model.service;

import com.ssafy.bu0305.model.dto.WeatherResponse;

/** 관광지 날씨 (F111) : 5일 일별 요약 */
public interface WeatherService {

    WeatherResponse forecast(double lat, double lng);
}
