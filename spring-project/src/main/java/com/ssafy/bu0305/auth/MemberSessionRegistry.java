package com.ssafy.bu0305.auth;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

import org.springframework.stereotype.Component;

import com.ssafy.bu0305.config.SessionConst;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.room.ws.RoomSocketRegistry;

import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpSessionAttributeListener;
import jakarta.servlet.http.HttpSessionBindingEvent;
import jakarta.servlet.http.HttpSessionEvent;
import jakarta.servlet.http.HttpSessionListener;

import lombok.RequiredArgsConstructor;

/** 회원 세션을 추적하고 세션 수명이 끝나면 여행방 연결도 닫는다. */
@Component
@RequiredArgsConstructor
public class MemberSessionRegistry implements HttpSessionAttributeListener, HttpSessionListener {

    private final RoomSocketRegistry sockets;
    private final Map<String, Set<HttpSession>> sessions = new HashMap<>();
    private final Object[] accountLocks = IntStream.range(0, 256).mapToObj(i -> new Object()).toArray();

    /** 로그인과 자격 변경 사이에 이전 비밀번호로 새 세션이 등록되지 않게 한다. */
    public Object accountLock(String userId) {
        String key = userId == null ? "" : userId.trim().toLowerCase(Locale.ROOT);
        return accountLocks[Math.floorMod(key.hashCode(), accountLocks.length)];
    }

    @Override
    public void attributeAdded(HttpSessionBindingEvent event) {
        track(event.getSession(), event.getName(), event.getValue(), null);
    }

    @Override
    public void attributeReplaced(HttpSessionBindingEvent event) {
        String name = event.getName();
        if (isLoginKey(name)) {
            track(event.getSession(), name, event.getSession().getAttribute(name), event.getValue());
        }
    }

    @Override
    public void attributeRemoved(HttpSessionBindingEvent event) {
        track(event.getSession(), event.getName(), null, event.getValue());
    }

    private synchronized void track(HttpSession session, String key, Object current, Object previous) {
        if (!isLoginKey(key)) {
            return;
        }
        if (previous instanceof Member member) {
            forget(member.getUserId(), session);
        }
        if (current instanceof Member member) {
            sessions.computeIfAbsent(member.getUserId(), ignored -> new HashSet<>()).add(session);
        }
    }

    private void forget(String userId, HttpSession session) {
        Set<HttpSession> known = sessions.get(userId);
        if (known != null) {
            known.remove(session);
            if (known.isEmpty()) {
                sessions.remove(userId);
            }
        }
    }

    public void revoke(String userId, HttpSession keep) {
        Set<HttpSession> known;
        synchronized (this) {
            known = Set.copyOf(sessions.getOrDefault(userId, Set.of()));
        }
        for (HttpSession session : known) {
            if (session.equals(keep)) {
                continue;
            }
            try {
                if (belongsTo(session, SessionConst.LOGIN_MEMBER, userId)) {
                    session.removeAttribute(SessionConst.LOGIN_MEMBER);
                    sockets.closeHttpSession(session.getId());
                }
                if (belongsTo(session, SessionConst.LOGIN_ADMIN, userId)) {
                    session.removeAttribute(SessionConst.LOGIN_ADMIN);
                }
            } catch (IllegalStateException expired) {
                // 만료된 세션은 sessionDestroyed 에서 정리한다.
            }
        }
    }

    @Override
    public void sessionDestroyed(HttpSessionEvent event) {
        HttpSession session = event.getSession();
        try {
            // 컨테이너가 속성을 정리하기 전 도착한 WebSocket 등록에서도 로그인을 끝낸 것으로 본다.
            session.removeAttribute(SessionConst.LOGIN_MEMBER);
            session.removeAttribute(SessionConst.LOGIN_ADMIN);
        } catch (IllegalStateException expired) {
            synchronized (this) {
                sessions.values().removeIf(known -> {
                    known.remove(session);
                    return known.isEmpty();
                });
            }
        } finally {
            sockets.closeHttpSession(session.getId());
        }
    }

    private static boolean isLoginKey(String key) {
        return SessionConst.LOGIN_MEMBER.equals(key) || SessionConst.LOGIN_ADMIN.equals(key);
    }

    private static boolean belongsTo(HttpSession session, String key, String userId) {
        return session.getAttribute(key) instanceof Member member && userId.equals(member.getUserId());
    }
}
