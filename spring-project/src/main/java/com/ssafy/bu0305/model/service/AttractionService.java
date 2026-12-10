package com.ssafy.bu0305.model.service;

import java.util.List;

import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.Hotplace;
import com.ssafy.bu0305.model.dto.MapPointsResult;
import com.ssafy.bu0305.model.dto.PageResponse;
import com.ssafy.bu0305.model.dto.SearchCondition;

/** 관광지 조회 (F101 ~ F103) */
public interface AttractionService {

    PageResponse<Attraction> search(SearchCondition cond);

    /** 지도 범위 안의 장소 점 (최대 500개, 범위가 너무 넓으면 조회하지 않는다) */
    MapPointsResult mapPoints(SearchCondition cond);

    Attraction getAttraction(int no);

    List<Attraction> getRecommendations(int size);

    /** 반경 5km 안의 다른 관광지 (거리순) */
    List<Attraction> nearbyAttractions(int no, int size);

    /** 반경 5km 안의 회원 핫플 (거리순) */
    List<Hotplace> nearbyHotplaces(int no, int size);
}
