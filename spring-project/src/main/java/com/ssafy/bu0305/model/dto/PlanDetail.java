package com.ssafy.bu0305.model.dto;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Data;

/** 계획 상세 : 계획 + 장소 목록 + 내 계획 여부 */
@Data
@AllArgsConstructor
public class PlanDetail {
    private Plan plan;
    private List<PlanItem> items;
    private boolean mine;
}
