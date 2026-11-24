package com.ssafy.bu0305.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/** 여행 계획 화면 (F104) : /plans, 새 계획, 수정은 로그인 필요, 보기(/plans/{id})는 공개 계획이면 누구나 */
@Controller
public class PlanPageController {

    @GetMapping("/plans")
    public String list() {
        return "plan/list";
    }

    @GetMapping("/plans/new")
    public String create() {
        return "plan/editor";
    }

    @GetMapping("/plans/{id:\\d+}/edit")
    public String edit(@PathVariable int id, Model model) {
        model.addAttribute("id", id);
        return "plan/editor";
    }

    @GetMapping("/plans/{id:\\d+}")
    public String view(@PathVariable int id, Model model) {
        model.addAttribute("id", id);
        return "plan/view";
    }
}
