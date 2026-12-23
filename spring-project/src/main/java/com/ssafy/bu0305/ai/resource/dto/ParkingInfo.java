package com.ssafy.bu0305.ai.resource.dto;

import java.util.List;

/** 주차 도구 결과. place 는 실제로 찾은 지점. 이름이 겹치면 found=false 와 candidates */
public record ParkingInfo(boolean found, String place, int stayMinutes, List<Lot> lots, List<String> notes,
        List<String> candidates) {

    /** distanceMeters 는 직선거리. fee 는 "무료"·"2시간에 약 6,000원"·"요금 정보 없음"·"요금 확인 못 함"(자료 준비 전) */
    public record Lot(String name, String addr, Integer distanceMeters, String fee) {
    }

    public static ParkingInfo none(int stayMinutes, List<String> notes, List<String> candidates) {
        return new ParkingInfo(false, null, stayMinutes, List.of(), notes, candidates);
    }
}
