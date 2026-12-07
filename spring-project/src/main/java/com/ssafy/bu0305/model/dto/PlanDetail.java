package com.ssafy.bu0305.model.dto;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Data;

/** 계획 상세 : 계획(+출발지·귀가지) + 지역 블록 + 장소 목록(각 장소의 regionIdx 가 블록 위치) + 블록 사이 교통편 + 귀가 교통편 + 내 계획 여부 */
@Data
@AllArgsConstructor
public class PlanDetail {
    private Plan plan;
    private List<PlanRegion> regions;
    private List<PlanItem> items;
    private List<PlanTransit> transits;
    /** 마지막 블록 → 귀가지 (없으면 null) */
    private PlanTransit returnTransit;
    private boolean mine;

    /** 귀가 교통편 없이 (여행방 계획안 등 예전 호출) */
    public PlanDetail(Plan plan, List<PlanRegion> regions, List<PlanItem> items, List<PlanTransit> transits, boolean mine) {
        this(plan, regions, items, transits, null, mine);
    }
}
