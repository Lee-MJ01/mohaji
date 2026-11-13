package com.ssafy.bu0305.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * 화면(View) 컨트롤러 : Thymeleaf 템플릿만 돌려준다.
 * 데이터는 각 화면의 JS 가 REST API(/api/**) 로 가져온다.
 */
@Controller
public class PageController {

    @GetMapping("/")
    public String index() {
        return "index";
    }

    // ---------- 관광지 (F101 ~ F103) ----------
    @GetMapping("/attractions")
    public String attractionList() {
        return "attraction/list";
    }

    @GetMapping("/attractions/{no}")
    public String attractionDetail(@PathVariable int no, Model model) {
        model.addAttribute("no", no);
        return "attraction/detail";
    }

    // ---------- 회원 (F107, F108) ----------
    @GetMapping("/members/join")
    public String join() {
        return "member/join";
    }

    @GetMapping("/members/login")
    public String login() {
        return "member/login";
    }

    @GetMapping("/members/mypage")
    public String mypage() {
        return "member/mypage";
    }

    @GetMapping("/members/modify")
    public String modify() {
        return "member/modify";
    }

    @GetMapping("/members/find-id")
    public String findId() {
        return "member/find-id";
    }

    @GetMapping("/members/find-pw")
    public String findPw() {
        return "member/find-pw";
    }
}
