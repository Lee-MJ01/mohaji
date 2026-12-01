package com.ssafy.bu0305.room.dto;

import java.time.LocalDateTime;

/** 화면에 보여 주는 멤버 정보 (스냅샷·MEMBER_JOINED 이벤트 공통) */
public record MemberInfo(String userId, String userName, String role, LocalDateTime joinedAt, boolean online) {

    public static MemberInfo of(RoomMember m, boolean online) {
        return new MemberInfo(m.getUserId(), m.getUserName(), m.getRole(), m.getJoinedAt(), online);
    }
}
