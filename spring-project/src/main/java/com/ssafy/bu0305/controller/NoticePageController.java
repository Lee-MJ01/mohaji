package com.ssafy.bu0305.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/** 공지사항 화면 (F109) : 등록·수정 화면은 AdminInterceptor 가 관리자만 통과시킨다 */
@Controller
public class NoticePageController {

    @GetMapping("/notices")
    public String list() {
        return "notice/list";
    }

    @GetMapping("/notices/{id:\\d+}")
    public String detail(@PathVariable int id, Model model) {
        model.addAttribute("id", id);
        return "notice/detail";
    }

    @GetMapping("/notices/new")
    public String write() {
        return "notice/form";
    }

    @GetMapping("/notices/{id:\\d+}/edit")
    public String edit(@PathVariable int id, Model model) {
        model.addAttribute("id", id);
        return "notice/form";
    }
}
