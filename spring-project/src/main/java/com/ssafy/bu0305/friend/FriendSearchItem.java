package com.ssafy.bu0305.friend;

/** 친구 이름·아이디 검색 결과 (relation: NONE | FRIEND | SENT | RECEIVED) */
public record FriendSearchItem(String userId, String userName, String relation) {
}
