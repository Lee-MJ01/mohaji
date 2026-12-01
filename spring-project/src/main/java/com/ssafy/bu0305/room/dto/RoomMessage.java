package com.ssafy.bu0305.room.dto;

import java.time.LocalDateTime;

import lombok.Data;

/** 여행방 대화 (userName은 JOIN, 시스템 메시지·탈퇴한 회원이면 null) */
@Data
public class RoomMessage {
    private Long messageId;
    private String roomId;
    private String userId;
    private String userName;
    private String kind;
    private String content;
    private LocalDateTime createdAt;
}
