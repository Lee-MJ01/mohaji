package com.ssafy.bu0305.controller.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.bu0305.auth.LoginMember;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.PlaceDtos.PlaceResult;
import com.ssafy.bu0305.model.dto.PlaceDtos.PlaceSearchResponse;
import com.ssafy.bu0305.model.dto.PlaceDtos.PlaceStatus;
import com.ssafy.bu0305.model.service.PlaceService;

import lombok.RequiredArgsConstructor;

/** 직접 고른 위치 (검색·지도 찍기는 로그인만 — 카카오 쿼터) */
@RestController
@RequestMapping("/api/places")
@RequiredArgsConstructor
public class PlaceRestController {

    private final PlaceService placeService;

    @GetMapping("/status")
    public PlaceStatus status() {
        return new PlaceStatus(placeService.available());
    }

    /** 카카오 장소 검색 → 계획에 넣을 수 있는 위치 (지역 코드 포함) */
    @GetMapping("/search")
    public PlaceSearchResponse search(@LoginMember Member login, @RequestParam String q,
            @RequestParam(required = false) Double lat, @RequestParam(required = false) Double lng,
            @RequestParam(required = false) String rect) {
        return placeService.search(q, lat, lng, rect);
    }

    /** 지도 찍기 : 좌표 → 이름·주소·지역 코드 */
    @GetMapping("/reverse")
    public PlaceResult reverse(@LoginMember Member login, @RequestParam double lat, @RequestParam double lng) {
        return placeService.reverse(lat, lng);
    }
}
