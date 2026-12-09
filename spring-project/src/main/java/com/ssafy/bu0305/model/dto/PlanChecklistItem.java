package com.ssafy.bu0305.model.dto;

import java.time.LocalDateTime;

import lombok.Data;

/** 개인 여행 계획의 준비물 체크리스트 한 항목 */
@Data
public class PlanChecklistItem {

    private Integer itemId;
    private Integer planId;
    private String title;
    private String category;
    private Boolean checked;
    private Integer seq;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
