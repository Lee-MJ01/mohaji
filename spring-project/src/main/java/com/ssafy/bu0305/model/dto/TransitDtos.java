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

    /** 두 지역 사이 실제로 편이 있는 터미널 쌍 (오늘 시간표 기준 편 수) */
    public record RoutePair(String fromId, String fromName, String toId, String toName, int count) {
    }

    /** pairs : 편이 많은 순. 없으면 빈 목록 + notice (직행 없음 / 이 지역 정보 없음) */
    public record RoutesResponse(List<RoutePair> pairs, String notice, boolean live) {
    }

    /** notice : 시외버스 당일만·지난 날짜·키 없음 등 안내 */
    /**
     * referenceDate : 참고 시간표면 실제로 조회한 날짜(보통 오늘), 그날 배차를 요청한 날짜로 옮겨 담았다는 뜻.
     * 고속버스(약 2일 뒤까지)·시외버스(당일만)는 먼 날짜의 배차를 주지 않아, 날마다 비슷한 오늘 배차로 대신 보여 준다
     */
    public record TimetableResponse(List<TransitOption> options, String notice, boolean live, java.time.LocalDate referenceDate) {
        public TimetableResponse(List<TransitOption> options, String notice, boolean live) {
            this(options, notice, live, null);
        }
    }
}
