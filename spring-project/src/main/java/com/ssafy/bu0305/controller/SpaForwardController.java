package com.ssafy.bu0305.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Vue SPA 의 화면 주소를 index.html(사용자) / admin.html(관리자, /admin/**) 로 넘긴다 (새로고침·주소 직접 입력이 되도록).
 * 실제 화면은 프론트(frontend/dist)의 Vue Router 가 그린다.
 * /api/**, /uploads/**, /sample/**, /assets/** 는 넣지 않는다 — 각자 원래 처리기가 받는다.
 * 새 화면 주소를 프론트 라우터에 추가하면 여기에도 추가한다.
 */
@Controller
public class SpaForwardController {

    @GetMapping({
            "/", "/attractions", "/attractions/**", "/plans", "/plans/**", "/hotplaces", "/hotplaces/**",
            "/boards", "/boards/**", "/rooms", "/rooms/**", "/notices", "/notices/**", "/qna", "/qna/**", "/news", "/chargers",
            "/members/**", "/ai", "/taste", "/bookmarks", "/friends" })
    public String spa() {
        return "forward:/index.html";
    }

    /** 관리자 화면은 별도 빌드(admin.html) */
    @GetMapping({ "/admin", "/admin/**" })
    public String adminSpa() {
        return "forward:/admin.html";
    }
}
