package com.ssafy.bu0305.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 직접 고른 위치 (관광지 DB 에 없는 숙소·식당·지도에서 찍은 곳). 계획 장소는 관광지 또는 이것 둘 중 하나다.
 * 지역 코드는 위치를 만들 때 서버(/api/places)가 한 번 계산해 준 값 — 블록 지역 키 계산용. 설계 : docs/CUSTOM_PLACES_PLAN.md
 */
@Data
@NoArgsConstructor
public class CustomPlace {
    public static final String PLACE = "PLACE";
    public static final String HOTEL = "HOTEL";
    /** 출발지·귀가지 (계획 장소로는 못 넣는다) */
    public static final String HOME = "HOME";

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
    /** 출발지·귀가지만 : 시도·구군 이름 (서버가 검증할 때 DB 값으로 채운다 — 블록 이름·역 찾기용). 계획 장소는 null */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String sidoName;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String gugunName;

    public CustomPlace(String name, String addr, Double lat, Double lng, Integer sidoCode, Integer gugunCode, String kind,
            String kakaoId) {
        this.name = name;
        this.addr = addr;
        this.lat = lat;
        this.lng = lng;
        this.sidoCode = sidoCode;
        this.gugunCode = gugunCode;
        this.kind = kind;
        this.kakaoId = kakaoId;
    }
}
