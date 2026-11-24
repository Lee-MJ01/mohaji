package com.ssafy.bu0305.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/** 핫플레이스 화면 (F105) : 새 글·수정은 LoginInterceptor 가 로그인 확인 */
@Controller
public class HotplacePageController {

    @GetMapping("/hotplaces")
    public String list() {
        return "hotplace/list";
    }

    @GetMapping("/hotplaces/{id:\\d+}")
    public String detail(@PathVariable int id, Model model) {
        model.addAttribute("id", id);
        return "hotplace/detail";
    }

    @GetMapping("/hotplaces/new")
    public String create() {
        return "hotplace/form";
    }

    @GetMapping("/hotplaces/{id:\\d+}/edit")
    public String edit(@PathVariable int id, Model model) {
        model.addAttribute("id", id);
        return "hotplace/form";
    }
}
