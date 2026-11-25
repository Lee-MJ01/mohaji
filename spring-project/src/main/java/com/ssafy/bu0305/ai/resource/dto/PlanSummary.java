package com.ssafy.bu0305.ai.resource.dto;

import com.ssafy.bu0305.model.dto.Plan;

/** 내 여행 계획 요약 */
public record PlanSummary(String title, String startDate, String endDate, int itemCount, boolean isPublic) {

    public static PlanSummary from(Plan p) {
        return new PlanSummary(p.getTitle(), p.getStartDate() == null ? null : p.getStartDate().toString(),
                p.getEndDate() == null ? null : p.getEndDate().toString(), p.getItemCount(),
                Boolean.TRUE.equals(p.getIsPublic()));
    }
}
