package com.ssafy.bu0305.room.dto;

import java.time.LocalDateTime;

import lombok.Data;

/** 여행방 할 일 */
@Data
public class RoomTask {
    private Integer taskId;
    private String roomId;
    private String title;
    private String assigneeId;
    private String assigneeName;
    private boolean done;
    private String createdBy;
    private String createdByName;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
