package com.ssafy.bu0305.room.event;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** 커밋된 뒤에만 방 소식이 나가고, 롤백되면 나가지 않는다 */
@SpringBootTest(properties = "enjoytrip.news.auto-crawl=false")
class RoomEventRelayTest {

    static final String ROOM = "11111111-2222-3333-4444-555555555555";

    @Autowired
    RoomEventPublisher publisher;
    @Autowired
    PlatformTransactionManager txManager;
    @MockitoBean
    SimpMessagingTemplate template;

    @BeforeEach
    void setUp() {
        reset(template);
    }

    @Test
    void rollback_sendsNothing() {
        new TransactionTemplate(txManager).executeWithoutResult(status -> {
            publisher.publish("CHAT", ROOM, null, Map.of("text", "안녕"));
            status.setRollbackOnly();
        });
        verify(template, never()).convertAndSend(any(String.class), any(Object.class));
    }

    @Test
    void commit_sendsOnceAfterCommit() {
        new TransactionTemplate(txManager).executeWithoutResult(status -> {
            publisher.publish("CHAT", ROOM, null, Map.of("text", "안녕"));
            // 커밋 전에는 아직 나가지 않는다
            verify(template, never()).convertAndSend(any(String.class), any(Object.class));
        });
        verify(template, times(1)).convertAndSend(eq("/topic/rooms/" + ROOM), any(RoomEvent.class));
    }

    @Test
    void noTransaction_sendsImmediately() {
        publisher.publish("PRESENCE", ROOM, null, Map.of("online", java.util.List.of()));
        verify(template, times(1)).convertAndSend(eq("/topic/rooms/" + ROOM), any(RoomEvent.class));
    }
}
