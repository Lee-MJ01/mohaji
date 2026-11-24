package com.ssafy.bu0305.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** 관광 뉴스 화면 (F106) */
@Controller
public class NewsPageController {

    @GetMapping("/news")
    public String list() {
        return "news/list";
    }
}
