package com.ssafy.bu0305.controller.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.bu0305.model.dto.AdminStats;
import com.ssafy.bu0305.model.service.AdminService;

import lombok.RequiredArgsConstructor;

/** 관리자 API : /api/admin/** 는 AdminInterceptor 가 관리자만 통과시킨다 */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminRestController {

    private final AdminService adminService;

    @GetMapping("/stats")
    public AdminStats stats() {
        return adminService.stats();
    }
}
