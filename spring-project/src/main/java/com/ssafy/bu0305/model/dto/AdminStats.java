package com.ssafy.bu0305.model.dto;

import java.time.LocalDateTime;

import lombok.Data;

/** 관리자 대시보드 통계 */
@Data
public class AdminStats {
    private int members;
    private int plans;
    private int hotplaces;
    private int boards;
    private int news;
    private LocalDateTime lastCrawledAt;
}
