package com.ssafy.bu0305.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/** 관리자 화면 : /admin/** 는 AdminInterceptor 가 보호 */
@Controller
public class AdminPageController {

    @GetMapping("/admin")
    public String dashboard() {
        return "admin/index";
    }

    @GetMapping("/admin/attractions/new")
    public String attractionNew() {
        return "admin/attraction-form";
    }

    @GetMapping("/admin/attractions/{no:\\d+}/edit")
    public String attractionEdit(@PathVariable int no, Model model) {
        model.addAttribute("no", no);
        return "admin/attraction-form";
    }
}
