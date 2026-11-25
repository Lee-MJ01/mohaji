package com.ssafy.bu0305.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** AI 여행 도우미 화면 (공개 페이지) */
@Controller
public class AiPageController {

    @GetMapping("/ai")
    public String ai() {
        return "ai/chat";
    }
}
