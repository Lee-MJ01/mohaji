package com.ssafy.bu0305.room.event;

import java.time.LocalDateTime;

/**
 * 방에서 일어난 일. payload는 바뀐 조각의 새 상태이고, 클라이언트는 그 조각만 교체한다.
 * actor가 null이면 시스템이 낸 이벤트.
 */
public record RoomEvent(String type, String roomId, Actor actor, Object payload, LocalDateTime at) {

    /** 이벤트를 일으킨 사람 */
    public record Actor(String userId, String name) {
    }
}
