package com.ssafy.bu0305.model.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 직접 고른 위치 (관광지 DB 에 없는 숙소·식당·지도에서 찍은 곳). 계획 장소는 관광지 또는 이것 둘 중 하나다.
 * 지역 코드는 위치를 만들 때 서버(/api/places)가 한 번 계산해 준 값 — 블록 지역 키 계산용. 설계 : docs/CUSTOM_PLACES_PLAN.md
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CustomPlace {
    public static final String PLACE = "PLACE";
    public static final String HOTEL = "HOTEL";

    private String name;
    private String addr;
    private Double lat;
    private Double lng;
    private Integer sidoCode;
    /** 시 단위 지역(서울~세종)이거나 모르면 null */
    private Integer gugunCode;
    /** PLACE | HOTEL (숙소 = 다음 날 출발 기준) */
    private String kind;
    /** 카카오 장소 ID (지도에서 찍었으면 null) */
    private String kakaoId;
}
