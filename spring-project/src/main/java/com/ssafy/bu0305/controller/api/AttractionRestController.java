package com.ssafy.bu0305.controller.api;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.PageResponse;
import com.ssafy.bu0305.model.dto.SearchCondition;
import com.ssafy.bu0305.model.service.AttractionService;

import lombok.RequiredArgsConstructor;

/** 관광지 조회 (F101 ~ F103) */
@RestController
@RequestMapping("/api/attractions")
@RequiredArgsConstructor
public class AttractionRestController {

    private final AttractionService attractionService;

    /** 지역(시도·구군) / 콘텐츠 유형 / 키워드 검색 + 페이징 */
    @GetMapping
    public PageResponse<Attraction> search(@ModelAttribute SearchCondition cond) {
        return attractionService.search(cond);
    }

    /** 메인 추천 */
    @GetMapping("/random")
    public List<Attraction> random(@RequestParam(defaultValue = "6") int size) {
        return attractionService.getRecommendations(size);
    }

    /** 상세 */
    @GetMapping("/{no:\\d+}")
    public Attraction detail(@PathVariable int no) {
        return attractionService.getAttraction(no);
    }
}
