package com.ssafy.bu0305.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

import com.ssafy.bu0305.config.SessionConst;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.room.ws.RoomSocketRegistry;

import jakarta.servlet.http.HttpSessionBindingEvent;
import jakarta.servlet.http.HttpSessionEvent;

class MemberSessionRegistryTest {

    @Test
    void 현재_세션을_뺀_같은_회원_세션을_끊고_만료시_소켓을_닫는다() {
        var sockets = mock(RoomSocketRegistry.class);
        var registry = new MemberSessionRegistry(sockets);
        var current = login(registry, "one", SessionConst.LOGIN_MEMBER);
        var other = login(registry, "one", SessionConst.LOGIN_MEMBER);
        var admin = login(registry, "one", SessionConst.LOGIN_ADMIN);
        var unrelated = login(registry, "two", SessionConst.LOGIN_MEMBER);

        registry.revoke("one", current);
        assertThat(current.getAttribute(SessionConst.LOGIN_MEMBER)).isNotNull();
        assertThat(other.getAttribute(SessionConst.LOGIN_MEMBER)).isNull();
        assertThat(admin.getAttribute(SessionConst.LOGIN_ADMIN)).isNull();
        assertThat(unrelated.getAttribute(SessionConst.LOGIN_MEMBER)).isNotNull();
        verify(sockets).closeHttpSession(other.getId());
        verify(sockets, never()).closeHttpSession(current.getId());

        registry.sessionDestroyed(new HttpSessionEvent(current));
        verify(sockets).closeHttpSession(current.getId());
    }

    private static MockHttpSession login(MemberSessionRegistry registry, String id, String key) {
        Member member = new Member();
        member.setUserId(id);
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(key, member);
        registry.attributeAdded(new HttpSessionBindingEvent(session, key, member));
        return session;
    }
}
