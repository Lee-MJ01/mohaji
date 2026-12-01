package com.ssafy.bu0305.model.dto;

/**
 * 지역 블록의 단위. 특별·광역시·세종(시도코드 1~8)은 시 단위, 도(31~39)는 시·군 단위.
 * 프론트 utils/plan.js 의 regionKey() 와 같은 규칙이어야 한다.
 */
public record RegionKey(int sidoCode, Integer gugunCode) {

    /** 시 단위로 묶는 시도코드 상한 (1 서울 ~ 8 세종) */
    static final int CITY_MAX_CODE = 8;

    public static RegionKey of(Integer areaCode, Integer siGunGuCode) {
        int sido = areaCode == null ? 0 : areaCode;
        boolean city = sido <= CITY_MAX_CODE;
        return new RegionKey(sido, city ? null : siGunGuCode);
    }

    /** 시 단위면 시도 이름, 시·군 단위면 구군 이름 */
    public static String name(Integer areaCode, String sidoName, String gugunName) {
        int sido = areaCode == null ? 0 : areaCode;
        String n = sido <= CITY_MAX_CODE ? sidoName : gugunName;
        return n == null || n.isBlank() ? (sidoName == null ? "지역 미상" : sidoName) : n;
    }
}
