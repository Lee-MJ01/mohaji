package com.ssafy.bu0305.auth;

import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

import com.ssafy.bu0305.config.SessionConst;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Member;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/** @LoginMember Member 파라미터에 세션 회원을 넣어 준다. required 인데 없으면 401 */
public class LoginMemberArgumentResolver implements HandlerMethodArgumentResolver {

    @Override
    public boolean supportsParameter(MethodParameter p) {
        return p.hasParameterAnnotation(LoginMember.class) && Member.class.isAssignableFrom(p.getParameterType());
    }

    @Override
    public Object resolveArgument(MethodParameter p, ModelAndViewContainer mav, NativeWebRequest req,
            WebDataBinderFactory f) {
        HttpServletRequest http = req.getNativeRequest(HttpServletRequest.class);
        HttpSession session = http == null ? null : http.getSession(false);
        Member m = session == null ? null : (Member) session.getAttribute(SessionConst.LOGIN_MEMBER);
        if (m == null && p.getParameterAnnotation(LoginMember.class).required()) {
            throw ApiException.unauthorized("로그인이 필요해요.");
        }
        return m;
    }
}
