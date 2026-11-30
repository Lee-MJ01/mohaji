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
}
