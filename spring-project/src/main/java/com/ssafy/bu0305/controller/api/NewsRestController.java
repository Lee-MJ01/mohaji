package com.ssafy.bu0305.controller.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.bu0305.model.dto.News;
import com.ssafy.bu0305.model.dto.NewsSearch;
import com.ssafy.bu0305.model.dto.PageResponse;
import com.ssafy.bu0305.model.service.NewsService;

import lombok.RequiredArgsConstructor;

/** 관광 뉴스 목록 (F106) : 지역 필터·제목 검색, 누구나 조회 */
@RestController
@RequestMapping("/api/news")
@RequiredArgsConstructor
public class NewsRestController {

    private final NewsService newsService;

    @GetMapping
    public PageResponse<News> list(@ModelAttribute NewsSearch cond) {
        return newsService.list(cond);
    }
}
