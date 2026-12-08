package com.ssafy.bu0305.controller.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.bu0305.auth.LoginMember;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.ParkingDtos.ParkingResponse;
import com.ssafy.bu0305.model.service.ParkingService;

import lombok.RequiredArgsConstructor;

/** 주변 주차장·예상 주차비 (로그인 필수 — 외부 API 쿼터 보호) */
@RestController
@RequestMapping("/api/parking")
@RequiredArgsConstructor
public class ParkingRestController {

    private final ParkingService parkingService;

    @GetMapping("/near")
    public ParkingResponse near(@LoginMember Member login, @RequestParam double lat, @RequestParam double lng,
            @RequestParam(defaultValue = "60") int stay) {
        return parkingService.near(lat, lng, stay);
    }
}
