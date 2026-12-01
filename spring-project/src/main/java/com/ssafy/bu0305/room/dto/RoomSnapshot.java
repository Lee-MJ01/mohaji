package com.ssafy.bu0305.room.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** 방 전체 상태 (접속·재접속 때 한 번에 받는다). 초대 토큰은 멤버에게만 내려간다 */
public record RoomSnapshot(TripRoom room, Me me, String inviteToken, List<MemberInfo> members,
        Map<String, List<LocalDate>> availability, List<RoomWish> wishes, List<RoomTask> tasks,
        List<RoomMessage> messages, boolean hasMoreMessages, Map<String, Integer> viewing) {

    public record Me(String userId, String role) {
    }
}
