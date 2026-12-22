package com.ssafy.bu0305.room.ws;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import com.ssafy.bu0305.config.SessionConst;
import com.ssafy.bu0305.model.dto.Member;

import jakarta.servlet.http.HttpSession;

/**
 * 로그인한 HTTP 세션이 있어야 실시간 연결을 맺는다. 없으면 401 로 거절.
 * 로그인 정보는 연결 속성에 복사해 두고 이후 검사는 그 값만 본다.
 */
public class LoginHandshakeInterceptor implements HandshakeInterceptor {

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler wsHandler,
            Map<String, Object> attributes) {
        if (request instanceof ServletServerHttpRequest servletRequest) {
            HttpSession session = servletRequest.getServletRequest().getSession(false);
            if (session != null && session.getAttribute(SessionConst.LOGIN_MEMBER) instanceof Member member) {
                attributes.put(RoomSocketRegistry.ATTR_USER_ID, member.getUserId());
                attributes.put(RoomSocketRegistry.ATTR_USER_NAME, member.getUserName());
                attributes.put(RoomSocketRegistry.ATTR_HTTP_SESSION, session.getId());
                attributes.put(RoomSocketRegistry.ATTR_HTTP_SESSION_REF, session);
                return true;
            }
        }
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        return false;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler wsHandler,
            Exception exception) {
    }
}
