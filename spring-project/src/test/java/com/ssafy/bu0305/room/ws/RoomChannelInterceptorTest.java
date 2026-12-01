package com.ssafy.bu0305.room.ws;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;

import com.ssafy.bu0305.room.TripRoomMapper;
import com.ssafy.bu0305.room.dto.RoomMember;

/** STOMP 프레임 검사: 멤버만 정확한 방 주소를 구독하고, presence 외에는 아무것도 보낼 수 없다 */
class RoomChannelInterceptorTest {

    static final String ROOM = "11111111-2222-3333-4444-555555555555";
    static final String OTHER_ROOM = "99999999-2222-3333-4444-555555555555";

    TripRoomMapper mapper = mock(TripRoomMapper.class);
    RoomSocketRegistry registry = mock(RoomSocketRegistry.class);
    MessageChannel channel = mock(MessageChannel.class);
    RoomChannelInterceptor interceptor = new RoomChannelInterceptor(mapper, registry);

    @BeforeEach
    void setUp() {
        when(mapper.findMember(ROOM, "alice")).thenReturn(new RoomMember());
    }

    private Message<byte[]> frame(StompCommand command, String destination, String userId) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(command);
        accessor.setSessionId("ws-1");
        accessor.setSubscriptionId("sub-1");
        if (destination != null) {
            accessor.setDestination(destination);
        }
        Map<String, Object> attrs = new HashMap<>();
        if (userId != null) {
            attrs.put(RoomSocketRegistry.ATTR_USER_ID, userId);
        }
        accessor.setSessionAttributes(attrs);
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    private void denied(Message<?> m) {
        assertThrows(MessageDeliveryException.class, () -> interceptor.preSend(m, channel));
    }

    @Test
    void subscribe_member_passesAndRegisters() {
        Message<?> m = frame(StompCommand.SUBSCRIBE, "/topic/rooms/" + ROOM, "alice");
        assertSame(m, interceptor.preSend(m, channel));
        verify(registry).subscribed("ws-1", "sub-1", ROOM);
    }

    @Test
    void subscribe_nonMember_denied() {
        denied(frame(StompCommand.SUBSCRIBE, "/topic/rooms/" + ROOM, "mallory"));
        denied(frame(StompCommand.SUBSCRIBE, "/topic/rooms/" + OTHER_ROOM, "alice"));
    }

    @Test
    void subscribe_withoutLoginAttributes_denied() {
        denied(frame(StompCommand.SUBSCRIBE, "/topic/rooms/" + ROOM, null));
    }

    @Test
    void subscribe_wildcardsAndOtherDestinations_denied() {
        denied(frame(StompCommand.SUBSCRIBE, "/topic/rooms/*", "alice"));
        denied(frame(StompCommand.SUBSCRIBE, "/topic/**", "alice"));
        denied(frame(StompCommand.SUBSCRIBE, "/topic/other", "alice"));
        denied(frame(StompCommand.SUBSCRIBE, "/topic/rooms/" + ROOM + "/extra", "alice"));
        denied(frame(StompCommand.SUBSCRIBE, "/topic/rooms/" + ROOM + "/", "alice"));
        denied(frame(StompCommand.SUBSCRIBE, "/user/queue/x", "alice"));
        denied(frame(StompCommand.SUBSCRIBE, null, "alice"));
        verify(registry, org.mockito.Mockito.never()).subscribed(any(), any(), any());
    }

    @Test
    void send_presenceByMember_passes() {
        Message<?> m = frame(StompCommand.SEND, "/app/rooms/" + ROOM + "/presence", "alice");
        assertSame(m, interceptor.preSend(m, channel));
    }

    @Test
    void send_otherThanPresence_denied() {
        denied(frame(StompCommand.SEND, "/app/rooms/" + ROOM + "/chat", "alice"));
        denied(frame(StompCommand.SEND, "/app/anything", "alice"));
        denied(frame(StompCommand.SEND, "/topic/rooms/" + ROOM, "alice"));
        denied(frame(StompCommand.SEND, "/app/rooms/" + ROOM + "/presence", "mallory"));
        denied(frame(StompCommand.SEND, "/app/rooms/" + OTHER_ROOM + "/presence", "alice"));
    }

    @Test
    void connectDisconnectUnsubscribe_pass() {
        for (StompCommand c : new StompCommand[] { StompCommand.CONNECT, StompCommand.DISCONNECT }) {
            Message<?> m = frame(c, null, "alice");
            assertSame(m, interceptor.preSend(m, channel));
        }
        Message<?> un = frame(StompCommand.UNSUBSCRIBE, null, "alice");
        assertSame(un, interceptor.preSend(un, channel));
        verify(registry).unsubscribed("ws-1", "sub-1");
    }

    @Test
    void otherCommands_denied() {
        denied(frame(StompCommand.ACK, null, "alice"));
        denied(frame(StompCommand.BEGIN, null, "alice"));
    }
}
