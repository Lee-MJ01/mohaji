package com.ssafy.bu0305.model.dto;

import java.time.LocalDateTime;
import java.util.Set;

import com.fasterxml.jackson.annotation.JsonIgnore;

import lombok.Data;

/** 지역 블록 사이 교통편 (도착 블록에 붙는다). 고른 시점의 시간표 값을 그대로 저장 */
@Data
public class PlanTransit {

    /** 도시 간 교통(TAGO) + 근교 이동 */
    public static final Set<String> MODES = Set.of("TRAIN", "EXPRESS", "INTERCITY", "AIR", "CAR", "TRANSIT");

    @JsonIgnore
    private Integer transitId;
    @JsonIgnore
    private Integer planId;
    @JsonIgnore
    private Integer toRegionId;
    /** 요청·응답의 regions 배열 위치 (도착 블록) */
    private Integer toRegionIdx;
    /** 자동 지역 묶기 시 도착 블록을 찾을 일차 (응답·요청 JSON 에는 노출하지 않음) */
    @JsonIgnore
    private Integer toDayNo;

    private String mode;
    /** 고를 때의 출발·도착 지역 키 (블록 순서가 바뀌면 화면에서 "다시 선택 필요") */
    private String fromKey;
    private String toKey;
    private String fromId;
    private String fromName;
    private String toId;
    private String toName;
    private String carrier;
    private String vehicleNo;
    private LocalDateTime depTime;
    private LocalDateTime arrTime;
    private Integer minutes;
    private Integer fare;
    /** 출발·도착 역 좌표 (역까지 가는 길) */
    private Double fromLat;
    private Double fromLng;
    private Double toLat;
    private Double toLng;
    /** 앞 장소 → 출발역 · 도착역 → 첫 장소 구간에서 고른 경로 (JSON, null = 자동) */
    private String inChoice;
    private String outChoice;
}
