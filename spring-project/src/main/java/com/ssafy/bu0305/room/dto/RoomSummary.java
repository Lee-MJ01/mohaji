package com.ssafy.bu0305.room.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

import lombok.Data;

/** 내 방 목록 한 줄 */
@Data
public class RoomSummary {
    private String roomId;
    private String title;
    private String status;
    private String role;
    private int memberCount;
    private LocalDate tripStart;
    private LocalDate tripEnd;
    private LocalDateTime activityAt;
    private boolean hasNews;
}
