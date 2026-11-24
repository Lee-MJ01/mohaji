package com.ssafy.bu0305.controller.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.bu0305.model.dto.EvChargerResponse;
import com.ssafy.bu0305.model.service.EvChargerService;

import lombok.RequiredArgsConstructor;

/** 전기차 충전소 (F114) : API 키는 서버에서만 사용, 키가 없으면 샘플 데이터(mock:true) */
@RestController
@RequestMapping("/api/ev-chargers")
@RequiredArgsConstructor
public class EvChargerRestController {

    private final EvChargerService evChargerService;

    @GetMapping
    public EvChargerResponse chargers(@RequestParam double lat, @RequestParam double lng,
            @RequestParam(defaultValue = "3") double radiusKm) {
        return evChargerService.stations(lat, lng, radiusKm);
    }
}
