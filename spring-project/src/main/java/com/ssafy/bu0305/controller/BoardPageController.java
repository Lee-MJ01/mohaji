package com.ssafy.bu0305.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/** 공유게시판 화면 (F110) : 템플릿만 돌려주고 데이터는 JS 가 /api/boards 로 가져온다 */
@Controller
public class BoardPageController {

    @GetMapping("/boards")
    public String list() {
        return "board/list";
    }

    @GetMapping("/boards/{id:\\d+}")
    public String detail(@PathVariable int id, Model model) {
        model.addAttribute("id", id);
        return "board/detail";
    }

    @GetMapping("/boards/new")
    public String write() {
        return "board/form";
    }

    @GetMapping("/boards/{id:\\d+}/edit")
    public String edit(@PathVariable int id, Model model) {
        model.addAttribute("id", id);
        return "board/form";
    }
}
