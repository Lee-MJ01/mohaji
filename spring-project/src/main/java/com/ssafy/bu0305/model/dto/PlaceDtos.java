package com.ssafy.bu0305.model.dto;

import java.util.List;

/** 직접 고른 위치 API (/api/places) 응답 */
public final class PlaceDtos {

    private PlaceDtos() {
    }

    /**
     * 계획에 넣을 수 있는 위치 하나 — 그대로 계획 장소의 place 가 된다(kind 는 추천값, 사용자가 바꿀 수 있음).
     * sidoCode·gugunCode 는 관광지와 같은 코드 체계. distance 는 기준 좌표를 줬을 때 m
     */
    public record PlaceResult(String kakaoId, String name, String addr, double lat, double lng, int sidoCode, Integer gugunCode,
            String sidoName, String gugunName, String category, String kind, Integer distance) {
    }

    /** live = 실제로 카카오에서 찾았는지 (연결하지 않았으면 빈 목록 + 안내) */
    public record PlaceSearchResponse(List<PlaceResult> places, boolean live, String notice) {
    }

    public record PlaceStatus(boolean available) {
    }
}
