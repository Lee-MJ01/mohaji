package com.ssafy.bu0305.model.dto;

import java.time.LocalTime;

import com.fasterxml.jackson.annotation.JsonIgnore;

import lombok.Data;

/** 여행 계획의 장소 한 곳 (Day 별 순서 seq) */
@Data
public class PlanItem {
    private Integer itemId;
    /** 안정 ID (UUID) — 저장해도 바뀌지 않는다. 공동 편집 op 가 이 값으로 장소를 가리킨다. 없으면 서버가 만든다 */
    private String uid;
    private Integer planId;
    /** DB 지역 블록 번호 (응답에는 regionIdx 로 대신 알려 준다) */
    @JsonIgnore
    private Integer regionId;
    /** 요청·응답의 regions 배열 위치 */
    private Integer regionIdx;
    private int dayNo;
    private int seq;
    /** 관광지 번호 — 직접 고른 위치(place)면 null. 둘 중 하나만 있어야 한다 */
    private Integer attractionNo;
    /** 직접 고른 위치 — 관광지면 null */
    private CustomPlace place;
    private LocalTime visitTime;
    /** 머무는 시간(분), null = 장소 유형별 기본값 (화면에서 계산) */
    private Integer stayMinutes;
    private Integer cost;
    private String memo;
    /** 순서 최적화 때 제자리 고정 */
    private boolean pinned;
    /** 앞 장소 → 이 장소 이동 수단, null = 블록 상속 */
    private String legMode;
    /** 앞 장소 → 이 장소 구간에서 고른 경로 (화면이 만든 JSON, null = 자동) */
    private String legChoice;

    // 조인 컬럼 (attractions + sidos + guguns). 직접 고른 위치면 place 값으로 채운다 (숙소면 contentTypeId 32)
    private String title;
    private String firstImage1;
    private Double latitude;
    private Double longitude;
    private Integer contentTypeId;
    private String sidoName;
    private String gugunName;
    private Integer areaCode;
    private Integer siGunGuCode;
}
