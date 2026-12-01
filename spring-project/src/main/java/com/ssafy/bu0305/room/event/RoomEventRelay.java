package com.ssafy.bu0305.room.event;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.ssafy.bu0305.room.ws.RoomSocketRegistry;

import lombok.RequiredArgsConstructor;

/**
 * 방 이벤트를 커밋이 끝난 뒤에만 방 구독자에게 보낸다 (롤백되면 아무것도 안 나간다).
 * 트랜잭션 밖에서 발행한 이벤트(접속 중 표시 등)는 fallbackExecution 으로 바로 보낸다.
 * 내보내기·나가기·방 삭제는 이벤트를 보낸 뒤 해당 연결을 닫는다.
 */
@Component
@RequiredArgsConstructor
public class RoomEventRelay {

    /** 방 삭제 이벤트가 구독자에게 닿을 시간을 주고 연결을 닫는다 */
    static final Duration DELETE_CLOSE_DELAY = Duration.ofMillis(300);

    private final SimpMessagingTemplate template;
    private final RoomSocketRegistry registry;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void relay(RoomEvent event) {
        template.convertAndSend("/topic/rooms/" + event.roomId(), event);

        switch (event.type()) {
            // 빠진 사람은 즉시 끊는다 (이후 이 방 구독은 멤버 검사에서 거절된다)
            case "MEMBER_KICKED", "MEMBER_LEFT" -> {
                if (event.payload() instanceof Map<?, ?> p && p.get("userId") instanceof String target) {
                    registry.closeUserInRoom(target, event.roomId());
                }
            }
            case "ROOM_DELETED" -> CompletableFuture.runAsync(() -> registry.closeRoom(event.roomId()),
                    CompletableFuture.delayedExecutor(DELETE_CLOSE_DELAY.toMillis(), TimeUnit.MILLISECONDS));
            default -> {
            }
        }
    }
}
