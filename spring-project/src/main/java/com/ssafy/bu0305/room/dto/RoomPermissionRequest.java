package com.ssafy.bu0305.room.dto;

import java.time.LocalDateTime;

import lombok.Data;

/** 여행방 공동 방장 권한 요청 */
@Data
public class RoomPermissionRequest {
    private Long requestId;
    private String roomId;
    private String userId;
    private String userName;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime decidedAt;
}
