package com.ssafy.bu0305.model.service;

import java.time.LocalDate;

import com.ssafy.bu0305.model.dto.TransitDtos.Located;
import com.ssafy.bu0305.model.dto.TransitDtos.StationsResponse;
import com.ssafy.bu0305.model.dto.TransitDtos.TimetableResponse;

/** 도시 간 교통편 (TAGO 열차·고속버스·시외버스·국내항공) */
public interface TransitService {

    /**
     * 역·터미널·공항. q 가 있으면 이름 검색, 없으면 블록 지역(region = 블록 이름, sido = 시도 이름, sidoCode)에 맞는 곳 추천
     */
    StationsResponse stations(String mode, Integer sidoCode, String region, String sido, String q);

    /** 역·터미널·공항 이름 → 좌표 (카카오 키워드 검색, near 주변 우선). 카카오 키가 없거나 못 찾으면 found=false */
    Located locate(String mode, String name, Double nearLat, Double nearLng);

    TimetableResponse timetable(String mode, String from, String to, LocalDate date, String fromName, String toName);

    /**
     * 고속·시외버스 : 두 블록 지역의 추천 터미널 가운데 오늘 실제로 편이 있는 쌍 (편 많은 순).
     * 같은 이름 터미널이 ID 여러 개로 나뉘어 있어(동대구 7개 등) 이름 단위로 모든 ID 를 본다
     */
    com.ssafy.bu0305.model.dto.TransitDtos.RoutesResponse routes(String mode, Integer fromSidoCode, String fromRegion, String fromSido,
            Integer toSidoCode, String toRegion, String toSido);
}
