package com.ssafy.bu0305.config;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.HandlerInterceptor;

import com.ssafy.bu0305.model.dto.Member;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/** 관리자 전용 API 보호 : 비로그인은 401, 로그인했지만 관리자가 아니면 403 (둘 다 JSON) */
public class AdminInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        HttpSession session = request.getSession(false);
        Member member = session == null ? null : (Member) session.getAttribute(SessionConst.LOGIN_MEMBER);

        if (member == null) {
            return new LoginInterceptor().preHandle(request, response, handler);
        }
        if (member.isAdmin()) {
            return true;
        }
        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"message\":\"관리자만 할 수 있어요.\"}");
        return false;
    }
}
