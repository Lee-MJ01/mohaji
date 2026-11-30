package com.ssafy.bu0305.model.dto;

import java.time.LocalDateTime;

import lombok.Data;

/** 관리 기록 (감사 로그) 한 줄 */
@Data
public class AdminLog {
    private Integer logId;
    private String adminId;
    private String action;
    private String targetType;
    private String targetId;
    private String summary;
    private LocalDateTime createdAt;
}
