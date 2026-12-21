package com.ssafy.bu0305.room.ws;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;

import com.ssafy.bu0305.room.event.RoomEventPublisher;

class RoomSocketRegistryTest {

    private RoomEventPublisher publisher;
    private RoomSocketRegistry registry;

    @BeforeEach
    void setUp() {
        publisher = mock(RoomEventPublisher.class);
        registry = new RoomSocketRegistry(publisher);
    }

    private static WebSocketSession mockSocket(String wsId, String userId, String httpSessionId) {
        WebSocketSession socket = mock(WebSocketSession.class);
        Map<String, Object> attrs = new HashMap<>();
        attrs.put(RoomSocketRegistry.ATTR_USER_ID, userId);
        attrs.put(RoomSocketRegistry.ATTR_HTTP_SESSION, httpSessionId);
        when(socket.getId()).thenReturn(wsId);
        when(socket.getAttributes()).thenReturn(attrs);
        return socket;
    }

    @Test
    void renameHttpSessionUpdatesConnectionSoCloseHttpSessionMatchesNewId() throws Exception {
        WebSocketSession socketA = mockSocket("ws-1", "traveler1", "S1");
        registry.register(socketA);

        registry.renameHttpSession("S1", "S2");

        // 옛 세션 ID로는 닫히지 않는다
        registry.closeHttpSession("S1");
        verify(socketA, never()).close(CloseStatus.POLICY_VIOLATION);

        // 갱신된 새 세션 ID로 닫힌다
        registry.closeHttpSession("S2");
        verify(socketA).close(CloseStatus.POLICY_VIOLATION);
    }

    @Test
    void reloginThenSwitchUserClosesOriginalSocket() throws Exception {
        // A 로그인(S1) -> 소켓 연결 -> A 동일 계정 재로그인(S1->S2) -> B 계정 로그인 시 closeHttpSession(S2)
        WebSocketSession socketA = mockSocket("ws-a", "traveler1", "S1");
        registry.register(socketA);

        registry.renameHttpSession("S1", "S2");
        registry.closeHttpSession("S2");

        verify(socketA).close(CloseStatus.POLICY_VIOLATION);
    }

    @Test
    void renameHttpSessionDoesNotAffectOtherSessionsAndIgnoresInvalidArgs() throws Exception {
        WebSocketSession socketA = mockSocket("ws-a", "traveler1", "S1");
        WebSocketSession socketOther = mockSocket("ws-other", "seaview", "S-other");
        registry.register(socketA);
        registry.register(socketOther);

        registry.renameHttpSession(null, "S2");
        registry.renameHttpSession("S1", null);
        registry.renameHttpSession("S1", "S1");
        registry.renameHttpSession("S1", "S2");

        registry.closeHttpSession("S2");

        verify(socketA).close(CloseStatus.POLICY_VIOLATION);
        verify(socketOther, never()).close(CloseStatus.POLICY_VIOLATION);
    }
}
