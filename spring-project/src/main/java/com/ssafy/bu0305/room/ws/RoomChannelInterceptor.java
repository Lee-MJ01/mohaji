package com.ssafy.bu0305.room.ws;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;

import com.ssafy.bu0305.room.RoomAccess;
import com.ssafy.bu0305.room.TripRoomMapper;

import lombok.RequiredArgsConstructor;

/**
 * 클라이언트가 보내는 STOMP 프레임 검사.
 * 구독은 정확히 /topic/rooms/{방 id} 이고 그 방 멤버일 때만, 전송은 /app/rooms/{방 id}/presence 만 멤버일 때만 허용한다.
 * 와일드카드·다른 경로·그 밖의 명령(ACK, BEGIN 등)은 모두 거절해 클라이언트가 ERROR 를 받는다.
 */
@RequiredArgsConstructor
public class RoomChannelInterceptor implements ChannelInterceptor {

    private static final Pattern SUBSCRIBE_DEST = Pattern.compile("^/topic/rooms/([0-9a-f-]{36})$");
    private static final Pattern PRESENCE_DEST = Pattern.compile("^/app/rooms/([0-9a-f-]{36})/presence$");

    private final TripRoomMapper mapper;
    private final RoomSocketRegistry registry;

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(message);
        StompCommand command = accessor.getCommand();
        if (command == null) {
            return message; // 하트비트
        }
        switch (command) {
            case CONNECT, STOMP, CONNECTED, DISCONNECT -> {
            }
            case UNSUBSCRIBE -> registry.unsubscribed(accessor.getSessionId(), accessor.getSubscriptionId());
            case SUBSCRIBE -> {
                String roomId = match(SUBSCRIBE_DEST, accessor.getDestination());
                String userId = requireMember(accessor, roomId);
                registry.subscribed(accessor.getSessionId(), accessor.getSubscriptionId(), roomId);
                // 멤버 검사와 구독 등록 사이에 퇴장·강퇴가 커밋될 수 있다
                if (mapper.findMember(roomId, userId) == null) {
                    registry.closeUserInRoom(userId, roomId);
                    throw denied();
                }
            }
            case SEND -> requireMember(accessor, match(PRESENCE_DEST, accessor.getDestination()));
            default -> throw denied();
        }
        return message;
    }

    /** 목적지가 패턴과 맞으면 방 id, 아니면 거절 */
    private String match(Pattern pattern, String destination) {
        if (destination == null) {
            throw denied();
        }
        Matcher m = pattern.matcher(destination);
        if (!m.matches()) {
            throw denied();
        }
        return m.group(1);
    }

    private String requireMember(StompHeaderAccessor accessor, String roomId) {
        Map<String, Object> attrs = accessor.getSessionAttributes();
        Object userId = attrs == null ? null : attrs.get(RoomSocketRegistry.ATTR_USER_ID);
        if (!(userId instanceof String uid) || mapper.findMember(roomId, uid) == null) {
            throw denied();
        }
        return uid;
    }

    private MessageDeliveryException denied() {
        return new MessageDeliveryException(RoomAccess.NOT_ALLOWED);
    }
}
