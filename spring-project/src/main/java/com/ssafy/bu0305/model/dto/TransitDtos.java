package com.ssafy.bu0305.model.dto;

import java.time.LocalDateTime;
import java.util.List;

/** 도시 간 교통편 조회 (/api/transit/**) */
public final class TransitDtos {

    private TransitDtos() {
    }

    /** 역·터미널·공항. city 는 TAGO 가 주는 시도 이름(없으면 null), recommended 는 블록 지역과 맞는 곳 */
    public record Station(String id, String name, String city, boolean recommended) {

        public Station withRecommended(boolean r) {
            return new Station(id, name, city, r);
        }
    }

    public record StationsResponse(List<Station> stations, boolean live) {
    }

    /** 시간표 한 줄 (수단별 필드를 하나로 맞춤) */
    public record TransitOption(String mode, String carrier, String vehicleNo, String depName, String arrName,
            LocalDateTime depTime, LocalDateTime arrTime, Integer minutes, Integer fare) {
    }

    /** 역·터미널·공항 좌표 (카카오 키워드 검색). found=false 면 좌표 없음 */
    public record Located(boolean found, String placeName, Double lat, Double lng) {
    }

    /** notice : 시외버스 당일만·지난 날짜·키 없음 등 안내 */
    public record TimetableResponse(List<TransitOption> options, String notice, boolean live) {
    }
}
