package com.ssafy.bu0305.room.event;

import java.time.LocalDateTime;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.room.event.RoomEvent.Actor;

import lombok.RequiredArgsConstructor;

/**
 * 서비스가 DB 쓰기 뒤에 호출하는 이벤트 발행 창구.
 * 스프링 이벤트로만 내보내고, 커밋이 끝난 뒤에 실시간으로 전달하는 일은 RoomEventRelay 가 한다.
 */
@Component
@RequiredArgsConstructor
public class RoomEventPublisher {

    private final ApplicationEventPublisher events;

    public void publish(String type, String roomId, Actor actor, Object payload) {
        events.publishEvent(new RoomEvent(type, roomId, actor, payload, LocalDateTime.now()));
    }
}
