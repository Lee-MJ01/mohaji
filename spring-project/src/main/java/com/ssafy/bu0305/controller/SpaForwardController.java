package com.ssafy.bu0305.controller;

import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

import jakarta.servlet.http.HttpServletResponse;

/**
 * Vue SPA 의 화면 주소를 index.html(사용자) / admin.html(관리자, /admin/**) 로 넘긴다 (새로고침·주소 직접 입력이 되도록).
 * 실제 화면은 프론트(frontend/dist)의 Vue Router 가 그린다.
 * /api/**, /uploads/**, /sample/**, /assets/** 는 넣지 않는다 — 각자 원래 처리기가 받는다.
 * 새 화면 주소를 프론트 라우터에 추가하면 여기에도 추가한다.
 */
@Controller
public class SpaForwardController {

    @GetMapping({
            "/", "/attractions", "/attractions/{no:\\d+}",
            "/plans", "/plans/new", "/plans/{id:\\d+}", "/plans/{id:\\d+}/edit",
            "/hotplaces", "/hotplaces/new", "/hotplaces/{id:\\d+}", "/hotplaces/{id:\\d+}/edit",
            "/boards", "/boards/new", "/boards/{id:\\d+}", "/boards/{id:\\d+}/edit",
            "/rooms", "/rooms/{id:[^.]+}", "/rooms/join/{token:[^.]+}",
            "/notices", "/notices/{id:\\d+}", "/qna", "/qna/new", "/qna/{id:\\d+}", "/qna/{id:\\d+}/edit",
            "/news", "/chargers", "/members/login", "/members/join", "/members/find-id", "/members/find-pw",
            "/members/mypage", "/members/modify", "/ai", "/taste", "/bookmarks", "/friends", "/terms", "/privacy" })
    public String spa(HttpServletResponse response) {
        alwaysCheck(response);
        return "forward:/index.html";
    }

    /** 관리자 화면은 별도 빌드(admin.html) */
    @GetMapping({ "/admin", "/admin/login", "/admin/notices", "/admin/notices/new",
            "/admin/notices/{id:\\d+}/edit", "/admin/qna", "/admin/qna/{id:\\d+}", "/admin/contents",
            "/admin/attractions", "/admin/attractions/new", "/admin/attractions/{no:\\d+}/edit",
            "/admin/news", "/admin/accounts" })
    public String adminSpa(HttpServletResponse response) {
        alwaysCheck(response);
        return "forward:/admin.html";
    }

    /** 새로 배포하면 화면 파일 이름이 바뀌므로, 브라우저가 옛 HTML 을 확인 없이 다시 쓰지 않게 한다 */
    private static void alwaysCheck(HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-cache");
    }
}
