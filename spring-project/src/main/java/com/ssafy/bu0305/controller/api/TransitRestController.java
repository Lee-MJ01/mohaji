package com.ssafy.bu0305.controller.api;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.bu0305.auth.LoginMember;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.TransitDtos.Located;
import com.ssafy.bu0305.model.dto.TransitDtos.StationsResponse;
import com.ssafy.bu0305.model.dto.TransitDtos.TimetableResponse;
import com.ssafy.bu0305.model.service.TransitService;

import lombok.RequiredArgsConstructor;

/** 도시 간 교통편 (계획 에디터의 연결 카드). 공공데이터 호출량을 지키려고 로그인한 사람만 쓴다 */
@RestController
@RequestMapping("/api/transit")
@RequiredArgsConstructor
public class TransitRestController {

    private final TransitService transitService;

    /** mode = TRAIN | EXPRESS | INTERCITY | AIR. q 가 있으면 이름 검색, 없으면 블록 지역 추천 */
    @GetMapping("/stations")
    public StationsResponse stations(@LoginMember Member login, @RequestParam String mode,
            @RequestParam(required = false) Integer sidoCode, @RequestParam(required = false) String region,
            @RequestParam(required = false) String sido, @RequestParam(required = false) String q) {
        return transitService.stations(mode, sidoCode, region, sido, q);
    }

    /** 역·터미널·공항 좌표 (역까지 가는 길·일정 계산용) */
    @GetMapping("/locate")
    public Located locate(@LoginMember Member login, @RequestParam String mode, @RequestParam String name,
            @RequestParam(required = false) Double lat, @RequestParam(required = false) Double lng) {
        return transitService.locate(mode, name, lat, lng);
    }

    /** 그날 운행편 (출발 시각순). 시외버스는 당일만 */
    @GetMapping("/timetable")
    public TimetableResponse timetable(@LoginMember Member login, @RequestParam String mode, @RequestParam String from,
            @RequestParam String to, @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) String fromName, @RequestParam(required = false) String toName) {
        return transitService.timetable(mode, from, to, date, fromName, toName);
    }
}
