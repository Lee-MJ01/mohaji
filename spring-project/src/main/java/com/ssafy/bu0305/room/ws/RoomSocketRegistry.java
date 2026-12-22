package com.ssafy.bu0305.room.ws;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;

import com.ssafy.bu0305.config.SessionConst;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.room.RoomPresence;

import jakarta.servlet.http.HttpSession;
import com.ssafy.bu0305.room.event.RoomEventPublisher;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 지금 열려 있는 실시간 연결 목록 (메모리, 서버 한 대 기준).
 * 누가 어느 방을 구독 중인지로 접속 중·보는 계획안을 알고, 내보내기·로그아웃 때 연결을 닫는다.
 * 세션 id 등 식별 값은 로그에 남기지 않는다.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class RoomSocketRegistry implements RoomPresence {

    static final String ATTR_USER_ID = "userId";
    static final String ATTR_USER_NAME = "userName";
    static final String ATTR_HTTP_SESSION = "httpSessionId";
    static final String ATTR_HTTP_SESSION_REF = "httpSession";

    private final RoomEventPublisher publisher;

    /** wsSessionId → 연결 */
    private final Map<String, Conn> conns = new ConcurrentHashMap<>();

    private static final class Conn {
        final String userId;
        volatile String httpSessionId;
        final WebSocketSession socket;
        /** subscriptionId → roomId */
        final Map<String, String> subs = new ConcurrentHashMap<>();
        /** roomId → 보고 있는 계획안 */
        final Map<String, Integer> viewing = new ConcurrentHashMap<>();

        Conn(String userId, String httpSessionId, WebSocketSession socket) {
            this.userId = userId;
            this.httpSessionId = httpSessionId;
            this.socket = socket;
        }

        boolean inRoom(String roomId) {
            return subs.containsValue(roomId);
        }
    }

    // ---------- 연결 등록·해제 (WebSocketHandlerDecorator 가 호출) ----------

    public void register(WebSocketSession socket) {
        Map<String, Object> attrs = socket.getAttributes();
        if (!(attrs.get(ATTR_USER_ID) instanceof String uid)) {
            close(socket); // 핸드셰이크 인터셉터를 거치지 않은 연결은 받지 않는다
            return;
        }
        String http = attrs.get(ATTR_HTTP_SESSION) instanceof String s ? s : null;
        conns.put(socket.getId(), new Conn(uid, http, socket));
        // 핸드셰이크 도중 로그아웃·만료·세션 변경이 있었으면 연결을 받지 않는다.
        if (attrs.get(ATTR_HTTP_SESSION_REF) instanceof HttpSession session && !isCurrentLogin(session, http, uid)) {
            unregister(socket.getId());
            close(socket);
        }
    }

    private static boolean isCurrentLogin(HttpSession session, String id, String userId) {
        try {
            return session.getId().equals(id) && session.getAttribute(SessionConst.LOGIN_MEMBER) instanceof Member member
                    && userId.equals(member.getUserId());
        } catch (IllegalStateException expired) {
            return false;
        }
    }

    public void unregister(String wsSessionId) {
        Conn conn = conns.remove(wsSessionId);
        if (conn != null) {
            conn.subs.values().stream().distinct().forEach(this::publishPresence);
        }
    }

    // ---------- 구독·계획안 보기 ----------

    public void subscribed(String wsSessionId, String subscriptionId, String roomId) {
        Conn conn = conns.get(wsSessionId);
        if (conn == null) {
            return;
        }
        conn.subs.put(subscriptionId == null ? roomId : subscriptionId, roomId);
        publishPresence(roomId);
    }

    public void unsubscribed(String wsSessionId, String subscriptionId) {
        Conn conn = conns.get(wsSessionId);
        if (conn == null || subscriptionId == null) {
            return;
        }
        String roomId = conn.subs.remove(subscriptionId);
        if (roomId != null) {
            if (!conn.inRoom(roomId)) {
                conn.viewing.remove(roomId);
            }
            publishPresence(roomId);
        }
    }

    /** 이 연결이 그 방을 구독 중일 때만 반영한다 */
    public void setViewing(String wsSessionId, String roomId, Integer proposalId) {
        Conn conn = conns.get(wsSessionId);
        if (conn == null || !conn.inRoom(roomId)) {
            return;
        }
        if (proposalId == null) {
            conn.viewing.remove(roomId);
        } else {
            conn.viewing.put(roomId, proposalId);
        }
        publishPresence(roomId);
    }

    // ---------- RoomPresence ----------

    @Override
    public Set<String> onlineUserIds(String roomId) {
        return conns.values().stream().filter(c -> c.inRoom(roomId)).map(c -> c.userId)
                .collect(Collectors.toCollection(TreeSet::new));
    }

    @Override
    public Map<String, Integer> viewing(String roomId) {
        Map<String, Integer> result = new LinkedHashMap<>();
        for (Conn c : conns.values()) {
            Integer p = c.viewing.get(roomId);
            if (p != null && c.inRoom(roomId)) {
                result.put(c.userId, p);
            }
        }
        return result;
    }

    // ---------- 연결 닫기 ----------

    public void closeUser(String userId) {
        closeWhere(c -> c.userId.equals(userId));
    }

    /** 그 방을 구독 중인 그 사람의 연결만 닫는다 */
    public void closeUserInRoom(String userId, String roomId) {
        closeWhere(c -> c.userId.equals(userId) && c.inRoom(roomId));
    }

    public void closeNonMembers(String roomId, Set<String> memberIds) {
        closeWhere(c -> c.inRoom(roomId) && !memberIds.contains(c.userId));
    }

    boolean isSubscribed(String sessionId, String roomId) {
        Conn conn = sessionId == null ? null : conns.get(sessionId);
        return conn != null && conn.inRoom(roomId);
    }

    /** 방이 없어질 때: 그 방 구독자 전부 */
    public void closeRoom(String roomId) {
        closeWhere(c -> c.inRoom(roomId));
    }

    public void closeHttpSession(String httpSessionId) {
        if (httpSessionId == null) {
            return;
        }
        closeWhere(c -> httpSessionId.equals(c.httpSessionId));
    }

    /** 세션 ID가 재발급될 때 기존 실시간 연결에 기록된 HTTP 세션 ID를 새 ID로 갱신한다 */
    public void renameHttpSession(String oldId, String newId) {
        if (oldId == null || newId == null || oldId.equals(newId)) {
            return;
        }
        for (Conn c : conns.values()) {
            if (oldId.equals(c.httpSessionId)) {
                c.httpSessionId = newId;
            }
        }
    }

    private void closeWhere(Predicate<Conn> filter) {
        List<Map.Entry<String, Conn>> targets = new ArrayList<>();
        for (Map.Entry<String, Conn> e : conns.entrySet()) {
            if (filter.test(e.getValue())) {
                targets.add(e);
            }
        }
        Set<String> rooms = new TreeSet<>();
        for (Map.Entry<String, Conn> e : targets) {
            // 접속 중 표시에서 바로 빠지도록 먼저 목록에서 지우고 소켓을 닫는다 (이후 해제 콜백은 할 일이 없다)
            if (conns.remove(e.getKey(), e.getValue())) {
                rooms.addAll(e.getValue().subs.values());
                close(e.getValue().socket);
            }
        }
        rooms.forEach(this::publishPresence);
    }

    private void close(WebSocketSession socket) {
        try {
            socket.close(CloseStatus.POLICY_VIOLATION);
        } catch (IOException | RuntimeException e) {
            log.debug("실시간 연결을 닫는 중 오류: {}", e.getClass().getSimpleName());
        }
    }

    // ---------- 접속 중 표시 알림 ----------

    private void publishPresence(String roomId) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("online", new ArrayList<>(onlineUserIds(roomId)));
        payload.put("viewing", viewing(roomId));
        try {
            publisher.publish("PRESENCE", roomId, null, payload);
        } catch (RuntimeException e) {
            // 접속 표시 실패가 구독·연결을 막으면 안 된다 (세션 id 등은 남기지 않음)
            log.warn("접속 중 표시 전달에 실패했어요: {}", e.getClass().getSimpleName());
        }
    }
}
