package com.ssafy.bu0305.room.dto;

import java.time.LocalDateTime;

import lombok.Data;

/** 여행방 멤버 (userName은 members JOIN) */
@Data
public class RoomMember {
    private String roomId;
    private String userId;
    private String userName;
    private String role;
    private LocalDateTime joinedAt;
    private LocalDateTime lastSeenAt;
}
