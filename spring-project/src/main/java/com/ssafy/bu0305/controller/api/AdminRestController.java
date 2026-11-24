package com.ssafy.bu0305.controller.api;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.bu0305.model.dto.AdminStats;
import com.ssafy.bu0305.model.service.AdminService;
import com.ssafy.bu0305.model.service.NewsService;

import lombok.RequiredArgsConstructor;

/** 관리자 API : /api/admin/** 는 AdminInterceptor 가 관리자만 통과시킨다 */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminRestController {

    private final AdminService adminService;
    private final NewsService newsService;

    @GetMapping("/stats")
    public AdminStats stats() {
        return adminService.stats();
    }

    /** 뉴스 지금 수집 : 새로 저장한 기사 수. 수집 중이면 409 */
    @PostMapping("/news/crawl")
    public Map<String, Integer> crawl() {
        return Map.of("inserted", newsService.crawl());
    }
}
