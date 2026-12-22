package com.ssafy.bu0305.controller.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.ssafy.bu0305.ai.chat.ConversationService;
import com.ssafy.bu0305.ai.chat.SessionChatStore;
import com.ssafy.bu0305.ai.chat.SessionDraftStore;
import com.ssafy.bu0305.auth.LoginMemberArgumentResolver;
import com.ssafy.bu0305.auth.LoginAttemptLimiter;
import com.ssafy.bu0305.auth.MemberSessionRegistry;
import com.ssafy.bu0305.config.SessionConst;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.service.AdminService;
import com.ssafy.bu0305.model.service.MemberService;
import com.ssafy.bu0305.room.ws.RoomSocketRegistry;

class AuthSessionTest {
    private MemberService memberService;
    private AdminService adminService;
    private ConversationService conversationService;
    private RoomSocketRegistry roomSockets;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        memberService = mock(MemberService.class);
        adminService = mock(AdminService.class);
        conversationService = mock(ConversationService.class);
        roomSockets = mock(RoomSocketRegistry.class);
        var attempts = new LoginAttemptLimiter(java.time.Clock.systemUTC());
        var sessions = new MemberSessionRegistry(roomSockets);
        mvc = MockMvcBuilders.standaloneSetup(
                        new AuthRestController(memberService, conversationService, roomSockets, attempts, sessions),
                        new AdminAuthRestController(adminService, roomSockets, attempts, sessions))
                .setCustomArgumentResolvers(new LoginMemberArgumentResolver())
                .build();
    }

    private static Member member(String userId) {
        Member m = new Member();
        m.setUserId(userId);
        m.setRole("USER");
        return m;
    }

    private static Member admin(String userId) {
        Member m = new Member();
        m.setUserId(userId);
        m.setRole("ADMIN");
        return m;
    }

    @Test
    void guestGetsNoContentWithoutCreatingSession() throws Exception {
        mvc.perform(get("/api/auth/session"))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""))
                .andExpect(result -> assertThat(result.getRequest().getSession(false)).isNull());
    }

    @Test
    void memberGetsSessionProfile() throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(SessionConst.LOGIN_MEMBER, member("traveler1"));

        mvc.perform(get("/api/auth/session").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value("traveler1"));
    }

    @Test
    void loginSwitchingUserClosesOldSessionSocketsBeforeRotatingSessionId() throws Exception {
        MockHttpSession session = new MockHttpSession(null, "old-session-id");
        session.setAttribute(SessionConst.LOGIN_MEMBER, member("traveler1"));
        when(memberService.login("seaview", "pw", false)).thenReturn(member("seaview"));

        // closeHttpSession 호출 시점에 session.getId()가 아직 옛 ID인지 직접 검증
        AtomicReference<String> sessionIdAtClose = new AtomicReference<>();
        doAnswer(inv -> {
            sessionIdAtClose.set(session.getId());
            return null;
        }).when(roomSockets).closeHttpSession("old-session-id");

        mvc.perform(post("/api/auth/login")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"seaview\",\"userPw\":\"pw\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value("seaview"));

        verify(roomSockets).closeHttpSession("old-session-id");
        verify(roomSockets, never()).renameHttpSession(anyString(), anyString());
        verifyNoMoreInteractions(roomSockets);
        assertThat(sessionIdAtClose.get()).isEqualTo("old-session-id");
        assertThat(session.getId()).isNotEqualTo("old-session-id");
    }

    @Test
    void loginSameUserDoesNotCloseSocketsAndRenamesHttpSessionAfterRotating() throws Exception {
        MockHttpSession session = new MockHttpSession(null, "same-session-id");
        session.setAttribute(SessionConst.LOGIN_MEMBER, member("traveler1"));
        when(memberService.login("traveler1", "pw", false)).thenReturn(member("traveler1"));

        AtomicReference<String> sessionIdAtRename = new AtomicReference<>();
        doAnswer(inv -> {
            sessionIdAtRename.set(session.getId());
            return null;
        }).when(roomSockets).renameHttpSession(anyString(), anyString());

        mvc.perform(post("/api/auth/login")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"traveler1\",\"userPw\":\"pw\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value("traveler1"));

        verify(roomSockets, never()).closeHttpSession(anyString());
        assertThat(session.getId()).isNotEqualTo("same-session-id");
        assertThat(sessionIdAtRename.get()).isEqualTo(session.getId());
        verify(roomSockets).renameHttpSession("same-session-id", session.getId());
        verifyNoMoreInteractions(roomSockets);
    }

    @Test
    void loginFromGuestSessionDoesNotCloseSocketsAndRenamesHttpSession() throws Exception {
        MockHttpSession session = new MockHttpSession(null, "guest-session-id");
        when(memberService.login("traveler1", "pw", false)).thenReturn(member("traveler1"));

        mvc.perform(post("/api/auth/login")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"traveler1\",\"userPw\":\"pw\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value("traveler1"));

        verify(roomSockets, never()).closeHttpSession(anyString());
        assertThat(session.getId()).isNotEqualTo("guest-session-id");
        verify(roomSockets).renameHttpSession("guest-session-id", session.getId());
        verifyNoMoreInteractions(roomSockets);
    }

    @Test
    void adminLoginRenamesHttpSessionAfterRotatingSessionId() throws Exception {
        MockHttpSession session = new MockHttpSession(null, "shared-session-id");
        session.setAttribute(SessionConst.LOGIN_MEMBER, member("traveler1"));
        when(adminService.login("admin1", "pw")).thenReturn(admin("admin1"));

        AtomicReference<String> sessionIdAtRename = new AtomicReference<>();
        doAnswer(inv -> {
            sessionIdAtRename.set(session.getId());
            return null;
        }).when(roomSockets).renameHttpSession(anyString(), anyString());

        mvc.perform(post("/api/admin/auth/login")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"admin1\",\"userPw\":\"pw\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value("admin1"));

        verify(roomSockets, never()).closeHttpSession(anyString());
        assertThat(session.getId()).isNotEqualTo("shared-session-id");
        assertThat(sessionIdAtRename.get()).isEqualTo(session.getId());
        verify(roomSockets).renameHttpSession("shared-session-id", session.getId());
        verifyNoMoreInteractions(roomSockets);
    }

    @Test
    void logoutClearsGuestChatAndDraftsWhileKeepingAdminSession() throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(SessionConst.LOGIN_MEMBER, member("traveler1"));
        session.setAttribute(SessionConst.LOGIN_ADMIN, admin("admin"));
        session.setAttribute(SessionChatStore.ATTR, new Object());
        session.setAttribute(SessionDraftStore.ATTR, new Object());

        mvc.perform(post("/api/auth/logout").session(session)).andExpect(status().isOk());

        assertThat(session.getAttribute(SessionConst.LOGIN_MEMBER)).isNull();
        assertThat(session.getAttribute(SessionChatStore.ATTR)).isNull();
        assertThat(session.getAttribute(SessionDraftStore.ATTR)).isNull();
        assertThat(session.getAttribute(SessionConst.LOGIN_ADMIN)).isNotNull();
    }

}
