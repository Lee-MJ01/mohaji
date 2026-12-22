package com.ssafy.bu0305.controller.api;

import java.util.Map;
import java.util.Objects;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.bu0305.ai.chat.ConversationService;
import com.ssafy.bu0305.ai.chat.SessionChatStore;
import com.ssafy.bu0305.ai.chat.SessionDraftStore;
import com.ssafy.bu0305.auth.LoginMember;
import com.ssafy.bu0305.auth.LoginAttemptLimiter;
import com.ssafy.bu0305.auth.MemberSessionRegistry;
import com.ssafy.bu0305.config.SessionConst;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.service.MemberService;
import com.ssafy.bu0305.room.ws.RoomSocketRegistry;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** 로그인 / 로그아웃 (F108) */
@RestController
@RequestMapping("/api/auth")
@Slf4j
@RequiredArgsConstructor
public class AuthRestController {

    private final MemberService memberService;
    private final ConversationService conversationService;
    private final RoomSocketRegistry roomSockets;
    private final LoginAttemptLimiter loginAttempts;
    private final MemberSessionRegistry sessions;

    @PostMapping("/login")
    public Member login(@RequestBody Member req, HttpServletRequest request) {
        Member result = loginAttempts.authenticate(request.getRemoteAddr(), req.getUserId(), () -> {
            synchronized (sessions.accountLock(req.getUserId())) {
                Member member = memberService.login(req.getUserId(), req.getUserPw(), false);
                return member == null ? null : establishSession(member, request);
            }
        });
        if (result == null) {
            throw ApiException.unauthorized("아이디 또는 비밀번호가 맞지 않아요.");
        }
        return result;
    }

    private Member establishSession(Member member, HttpServletRequest request) {
        // 세션 고정 공격 방지 : 로그인 시 세션 ID 를 새로 발급
        HttpSession session = request.getSession();
        String oldId = session.getId();
        // 이미 다른 사용자가 로그인돼 있던 세션이면 옛 세션 ID 로 열린 여행방 실시간 연결을 먼저 끊는다
        Member prev = (Member) session.getAttribute(SessionConst.LOGIN_MEMBER);
        boolean switchingUser = prev != null && !Objects.equals(prev.getUserId(), member.getUserId());
        if (switchingUser) {
            session.removeAttribute(SessionConst.LOGIN_MEMBER);
            roomSockets.closeHttpSession(oldId);
        }
        request.changeSessionId();
        if (!switchingUser) {
            roomSockets.renameHttpSession(oldId, session.getId());
        }
        session.setAttribute(SessionConst.LOGIN_MEMBER, member);
        // 로그인 전에 나눈 대화·일정 초안을 계정으로 옮긴다
        try {
            conversationService.migrateGuest(session, member.getUserId());
        } catch (Exception e) {
            log.warn("비회원 대화 이전에 실패했어요 (로그인은 그대로 진행): {}", e.getClass().getSimpleName());
        }
        return member;
    }

    @PostMapping("/logout")
    public Map<String, String> logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            // 이 로그인으로 열린 실시간 연결(여행방)을 모두 끊는다
            // 쿠키(JSESSIONID)는 관리자 세션과 같이 쓴다.
            synchronized (session) {
                session.removeAttribute(SessionConst.LOGIN_MEMBER);
                session.removeAttribute(SessionChatStore.ATTR);
                session.removeAttribute(SessionDraftStore.ATTR);
            }
            roomSockets.closeHttpSession(session.getId());
        }
        return Map.of("message", "로그아웃했어요.");
    }

    /** 부팅 시 로그인 상태 확인 (비로그인 204, 세션을 새로 만들지 않는다) */
    @GetMapping("/session")
    public ResponseEntity<Member> session(@LoginMember(required = false) Member member) {
        if (member == null) {
            return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(member);
    }

    /** 현재 로그인 회원 (비로그인 401) */
    @GetMapping("/me")
    public Member me(HttpSession session) {
        Member member = (Member) session.getAttribute(SessionConst.LOGIN_MEMBER);
        if (member == null) {
            throw ApiException.unauthorized("로그인이 필요합니다.");
        }
        return member;
    }
}
