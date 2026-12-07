package com.ssafy.bu0305.friend;

import java.time.LocalDateTime;
import java.util.List;

/** 내 친구 화면 : 친구 · 받은 요청 · 보낸 요청 (각각 최근 순) */
public record FriendList(List<Item> friends, List<Item> received, List<Item> sent) {

    /** at = 친구가 된 시각(친구) 또는 요청 시각(요청) */
    public record Item(String userId, String userName, LocalDateTime at) {
    }
}
