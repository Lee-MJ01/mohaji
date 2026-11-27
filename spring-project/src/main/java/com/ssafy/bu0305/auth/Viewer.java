package com.ssafy.bu0305.auth;

import java.util.regex.Pattern;

import com.ssafy.bu0305.config.SessionConst;
import com.ssafy.bu0305.model.dto.Member;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/**
 * 조회수를 셀 때의 "시청자". 컨트롤러 파라미터에 Viewer 를 선언하면 ViewerArgumentResolver 가 채운다.
 *
 * @param key       로그인 회원은 "m:회원ID"(기기가 달라도 같은 사람), 비로그인은 "s:세션ID"
 * @param countable false 면 세지 않는다 : 사람이 아닌 요청(봇·스크립트·브라우저 미리 가져오기),
 *                  또는 프런트가 "보기가 아닌 읽기"(홈 미리보기·수정 폼)라고 X-No-View 헤더로 알린 요청
 */
public record Viewer(String key, boolean countable) {

    /** 프런트가 미리보기·수정 폼처럼 "보기"가 아닌 용도로 상세를 읽을 때 붙이는 헤더 */
    public static final String NO_VIEW_HEADER = "X-No-View";

    /** User-Agent 에 이 단어가 있으면 사람이 아닌 요청으로 본다 */
    private static final Pattern NON_HUMAN = Pattern.compile(
            "bot|crawl|spider|slurp|curl|wget|python|java/|okhttp|httpclient|headless|postman|insomnia|scrapy|facebookexternalhit",
            Pattern.CASE_INSENSITIVE);

    public static Viewer from(HttpServletRequest req) {
        HttpSession existing = req.getSession(false);
        Member login = existing == null ? null : (Member) existing.getAttribute(SessionConst.LOGIN_MEMBER);
        boolean human = isHuman(req);
        if (login != null) {
            return new Viewer("m:" + login.getUserId(), human);
        }
        if (!human) {
            // 봇에게 세션을 새로 만들어 주지 않는다
            return new Viewer("bot", false);
        }
        return new Viewer("s:" + req.getSession(true).getId(), true);
    }

    static boolean isHuman(HttpServletRequest req) {
        String ua = req.getHeader("User-Agent");
        if (ua == null || ua.isBlank() || NON_HUMAN.matcher(ua).find()) {
            return false;
        }
        return !isPrefetch(req.getHeader("Sec-Purpose")) && !isPrefetch(req.getHeader("Purpose"))
                && !isPrefetch(req.getHeader("X-Moz")) && req.getHeader(NO_VIEW_HEADER) == null;
    }

    private static boolean isPrefetch(String header) {
        return header != null && (header.contains("prefetch") || header.contains("prerender"));
    }
}
