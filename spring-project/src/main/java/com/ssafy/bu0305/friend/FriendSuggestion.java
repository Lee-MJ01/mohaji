package com.ssafy.bu0305.friend;

import lombok.Data;

/** 친구 추천 : 같은 여행방에 있는 사람 (rooms = 함께 있는 방 수) */
@Data
public class FriendSuggestion {
    private String userId;
    private String userName;
    private int rooms;
}
