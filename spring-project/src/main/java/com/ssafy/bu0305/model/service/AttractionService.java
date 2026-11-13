package com.ssafy.bu0305.model.service;

import java.util.List;

import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.PageResponse;
import com.ssafy.bu0305.model.dto.SearchCondition;

/** 관광지 조회 (F101 ~ F103) */
public interface AttractionService {

    PageResponse<Attraction> search(SearchCondition cond);

    Attraction getAttraction(int no);

    List<Attraction> getRecommendations(int size);
}
