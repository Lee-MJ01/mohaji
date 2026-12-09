package com.ssafy.bu0305.model.dto;

import java.time.LocalDateTime;

import lombok.Data;

/** attraction_hours 테이블 캐시 행 (내부 영속화용) */
@Data
public class AttractionHoursRow {
    private int attractionNo;
    private Integer contentId;
    private String openHours;
    private String restDate;
    private String breakTime;
    private String closedDays;
    private LocalDateTime fetchedAt;
    private String status;
}
