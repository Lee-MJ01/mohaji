package com.ssafy.bu0305.model.dto;

import java.time.LocalDate;

/** 하루치 날씨 요약 : 최저·최고 기온, 강수확률(%), 대표 아이콘 */
public record DailyWeather(LocalDate date, int min, int max, int pop, String icon, String description) {
}
