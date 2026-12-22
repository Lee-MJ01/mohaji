package com.ssafy.bu0305.model.dto;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 계획 등록·수정 요청 : 계획 + 장소 전체를 한 번에 받는다 */
@Data
public class PlanRequest {

    @NotBlank(message = "제목을 입력해 주세요.")
    @Size(max = 100, message = "제목은 100자까지예요.")
    private String title;

    @NotNull(message = "출발일을 골라 주세요.")
    private LocalDate startDate;

    @NotNull(message = "도착일을 골라 주세요.")
    private LocalDate endDate;

    @PositiveOrZero(message = "예산은 0 이상이어야 해요.")
    private Integer budget;

    @Size(max = 1000, message = "메모는 1000자까지예요.")
    private String memo;

    private Boolean isPublic = false;

    /** 기본 이동 수단 CAR, TRANSIT, WALK (없으면 TRANSIT) */
    private String defaultMode;

    private Boolean autoWalk = true;

    /** 하루 일정 시작 시각 "HH:mm" (없으면 09:00) */
    private java.time.LocalTime dayStart;

    /** Day 별 출발 시각 "HH:mm" (null·빈 값 = dayStart 그대로), Day 수 이하 (16_day_plan.sql) */
    private List<String> dayStarts = new ArrayList<>();

    /** 지역 블록 (Day·순서대로). 비어 있으면 서버가 같은 Day 안 연속한 같은 지역 장소를 묶는다 */
    @Valid
    @Size(max = 60, message = "지역 블록은 60개까지 만들 수 있어요.")
    private List<PlanRegion> regions = new ArrayList<>();

    @Valid
    @Size(max = 100, message = "장소는 100개까지 담을 수 있어요.")
    private List<PlanItem> items = new ArrayList<>();

    /** 지역 블록 사이 교통편 (toRegionIdx = 도착 블록 위치). 출발지가 있으면 첫 블록(0)으로 오는 교통편도 */
    @Valid
    @Size(max = 60, message = "교통편은 60개까지예요.")
    private List<PlanTransit> transits = new ArrayList<>();

    /** 여행 출발지 (직접 고른 위치, kind 는 HOME 으로 맞춤) — 없으면 null (18_plan_endpoints.sql) */
    private CustomPlace origin;
    /** 귀가 SAME(출발지로, 기본) · PLACE(returnTo 로) · NONE(편도) */
    private String returnMode;
    /** returnMode = PLACE 일 때 귀가지 */
    private CustomPlace returnTo;
    /** 마지막 장소 → 귀가지(같은 지역) 이동 수단 CAR·TRANSIT·WALK (null = 자동) · 고른 경로 JSON (21_return_leg.sql) */
    private String returnLegMode;
    private String returnLegChoice;
    /** 마지막 블록 → 귀가지 교통편 (toRegionIdx 없음) */
    @Valid
    private PlanTransit returnTransit;

    /**
     * 화면에서 계산한 경비 값 (1인 기준, 38_plan_cost_extras.sql) — 시내 교통비, 그중 출발지·귀가지 구간을 뺀 값, 주차비 추정.
     * 목록 합계용. 길찾기·주차장 조회 결과라 서버가 다시 계산하지 않는다 (null = 모름)
     */
    @PositiveOrZero(message = "경비 값을 확인해 주세요.")
    private Integer moveFare;
    @PositiveOrZero(message = "경비 값을 확인해 주세요.")
    private Integer moveFarePublic;
    @PositiveOrZero(message = "경비 값을 확인해 주세요.")
    private Integer parkingCost;
}
