package com.ssafy.bu0305.room.event;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.ssafy.bu0305.room.TripRoomMapper;
import com.ssafy.bu0305.room.dto.RoomMember;
import com.ssafy.bu0305.room.ws.RoomSocketRegistry;

import lombok.RequiredArgsConstructor;

/**
 * 방 이벤트를 커밋이 끝난 뒤에만 방 구독자에게 보낸다 (롤백되면 아무것도 안 나간다).
 * 트랜잭션 밖에서 발행한 이벤트(접속 중 표시 등)는 fallbackExecution 으로 바로 보낸다.
 * 내보내기·나가기는 대상 연결을 먼저 닫는다. 방 삭제는 이벤트를 보낸 뒤 연결을 닫는다.
 */
@Component
@RequiredArgsConstructor
public class RoomEventRelay {

    /** 방 삭제 이벤트가 구독자에게 닿을 시간을 주고 연결을 닫는다 */
    static final Duration DELETE_CLOSE_DELAY = Duration.ofMillis(300);

    private final SimpMessagingTemplate template;
    private final RoomSocketRegistry registry;
    private final TripRoomMapper mapper;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void relay(RoomEvent event) {
        String roomId = event.roomId();
        boolean deleted = "ROOM_DELETED".equals(event.type());
        if (("MEMBER_KICKED".equals(event.type()) || "MEMBER_LEFT".equals(event.type()))
                && event.payload() instanceof Map<?, ?> p && p.get("userId") instanceof String target) {
            registry.closeUserInRoom(target, roomId);
        }
        // 다른 트랜잭션의 이벤트가 퇴장 알림보다 먼저 도착해도 현재 멤버에게만 전송한다
        if (!deleted && !registry.onlineUserIds(roomId).isEmpty()) {
            registry.closeNonMembers(roomId, mapper.listMembers(roomId).stream()
                    .map(RoomMember::getUserId).collect(Collectors.toSet()));
        }
        template.convertAndSend("/topic/rooms/" + roomId, event);
        if (deleted) {
            CompletableFuture.runAsync(() -> registry.closeRoom(roomId),
                    CompletableFuture.delayedExecutor(DELETE_CLOSE_DELAY.toMillis(), TimeUnit.MILLISECONDS));
        }
    }
}
