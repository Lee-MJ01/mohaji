package com.ssafy.bu0305.model.dto;

import lombok.Data;

/** 관광지 (attractions + 시도/구군 이름) */
@Data
public class Attraction {
    private int no;
    private Integer contentId;
    private String title;
    private Integer contentTypeId;
    private Integer areaCode;
    private Integer siGunGuCode;
    private String firstImage1;
    private String firstImage2;
    private Double latitude;
    private Double longitude;
    private String tel;
    private String addr1;
    private String addr2;
    private String homepage;
    private String overview;

    // 조인 컬럼
    private String sidoName;
    private String gugunName;
    private String contentTypeName;

    /** 근처 조회 시 기준 지점까지의 직선거리(km) */
    private Double distanceKm;

    /** 공개 여행 계획에 담긴 횟수 (일정 후보 조회에서만 채운다) */
    private Integer popularity;
}
