package com.ssafy.bu0305.controller.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.bu0305.model.dto.WeatherResponse;
import com.ssafy.bu0305.model.service.WeatherService;

import lombok.RequiredArgsConstructor;

/** 관광지 날씨 (F111) : 외부 API 키는 서버에서만 사용 */
@RestController
@RequestMapping("/api/weather")
@RequiredArgsConstructor
public class WeatherRestController {

    private final WeatherService weatherService;

    @GetMapping
    public WeatherResponse weather(@RequestParam double lat, @RequestParam double lng) {
        return weatherService.forecast(lat, lng);
    }
}
