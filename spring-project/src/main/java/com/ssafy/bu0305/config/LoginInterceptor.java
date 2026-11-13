package com.ssafy.bu0305.config;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/** 로그인이 필요한 화면/API 보호 : 화면은 로그인 페이지로, API 는 401 JSON 으로 응답 */
public class LoginInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        HttpSession session = request.getSession(false);
        if (session != null && session.getAttribute(SessionConst.LOGIN_MEMBER) != null) {
            return true;
        }

        String uri = request.getRequestURI();
        if (uri.startsWith(request.getContextPath() + "/api/")) {
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write("{\"message\":\"로그인이 필요합니다.\"}");
        } else {
            response.sendRedirect(request.getContextPath() + "/members/login?redirect="
                    + java.net.URLEncoder.encode(uri, java.nio.charset.StandardCharsets.UTF_8));
        }
        return false;
    }
}
