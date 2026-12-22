package com.ssafy.bu0305.auth;

import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.servlet.HandlerMapping;

import com.ssafy.bu0305.config.SessionConst;
import com.ssafy.bu0305.model.dto.Member;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;

/** 공개 콘텐츠의 로그인 아이디는 작성자 본인과 관리자 API 에만 보인다. */
public class OwnerIdSerializer extends ValueSerializer<String> {

    @Override
    public void serialize(String userId, JsonGenerator generator, SerializationContext context) {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs
                && canSee(attrs.getRequest(), userId)) {
            generator.writeString(userId);
        } else {
            generator.writeNull();
        }
    }

    private boolean canSee(HttpServletRequest request, String userId) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return false;
        }
        try {
            Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
            return (pattern instanceof String path && path.startsWith("/api/admin/")
                    && session.getAttribute(SessionConst.LOGIN_ADMIN) instanceof Member)
                    || (session.getAttribute(SessionConst.LOGIN_MEMBER) instanceof Member member
                            && userId.equals(member.getUserId()));
        } catch (IllegalStateException expired) {
            return false;
        }
    }
}
