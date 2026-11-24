package com.ssafy.bu0305.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** 전기차 충전소 화면 (F114) */
@Controller
public class ChargerPageController {

    @GetMapping("/chargers")
    public String list() {
        return "charger/list";
    }
}
