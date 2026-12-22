package com.ssafy.bu0305.controller.api;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.bu0305.auth.LoginAdmin;
import com.ssafy.bu0305.auth.LoginAttemptLimiter;
import com.ssafy.bu0305.auth.MemberSessionRegistry;
import com.ssafy.bu0305.config.SessionConst;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.AdminPasswordForm;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.service.AdminService;
import com.ssafy.bu0305.room.ws.RoomSocketRegistry;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * 관리자 전용 로그인·로그아웃·내 정보·비밀번호 변경.
 * 사용자 세션(LOGIN_MEMBER)과 키가 다르고, 쿠키(JSESSIONID)는 하나라 로그아웃은 invalidate() 하지 않고 자기 키만 지운다.
 * /login 외에는 AdminInterceptor 가 관리자 세션을 확인한다.
 */
@RestController
@RequestMapping("/api/admin/auth")
@RequiredArgsConstructor
public class AdminAuthRestController {

    private final AdminService adminService;
    private final RoomSocketRegistry roomSockets;
    private final LoginAttemptLimiter loginAttempts;
    private final MemberSessionRegistry sessions;

    @PostMapping("/login")
    public Member login(@RequestBody Member req, HttpServletRequest request) {
        Member result = loginAttempts.authenticate(request.getRemoteAddr(), req.getUserId(), () -> {
            synchronized (sessions.accountLock(req.getUserId())) {
                Member admin = adminService.login(req.getUserId(), req.getUserPw());
                return admin == null ? null : establishSession(admin, request);
            }
        });
        if (result == null) {
            throw ApiException.unauthorized("아이디 또는 비밀번호가 맞지 않아요.");
        }
        return result;
    }

    private Member establishSession(Member admin, HttpServletRequest request) {
        // 세션 고정 공격 방지 : 로그인 시 세션 ID 를 새로 발급
        HttpSession session = request.getSession();
        String oldId = session.getId();
        request.changeSessionId();
        // 같은 브라우저의 사용자 여행방 소켓이 옛 세션 ID 에 남지 않게 새 ID 로 갱신한다
        roomSockets.renameHttpSession(oldId, session.getId());
        session.setAttribute(SessionConst.LOGIN_ADMIN, admin);
        return admin;
    }

    @PostMapping("/logout")
    public Map<String, String> logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.removeAttribute(SessionConst.LOGIN_ADMIN);
        }
        return Map.of("message", "로그아웃했어요.");
    }

    /** 현재 로그인한 관리자 */
    @GetMapping("/me")
    public Member me(@LoginAdmin Member admin) {
        return admin;
    }

    @PutMapping("/password")
    public Map<String, String> changePassword(@LoginAdmin Member admin, @Valid @RequestBody AdminPasswordForm form,
            HttpSession session) {
        synchronized (sessions.accountLock(admin.getUserId())) {
            adminService.changePassword(admin, form.currentPassword(), form.newPassword());
            sessions.revoke(admin.getUserId(), session);
        }
        return Map.of("message", "비밀번호를 바꿨어요.");
    }
}
