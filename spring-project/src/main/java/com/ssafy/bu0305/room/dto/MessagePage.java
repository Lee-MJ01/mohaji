package com.ssafy.bu0305.room.dto;

import java.util.List;

/** 대화 한 쪽 (오래된 → 최신 순, hasMore 면 더 오래된 대화가 남아 있음) */
public record MessagePage(List<RoomMessage> messages, boolean hasMore) {
}
