package com.ssafy.bu0305.model.service;

import java.util.List;

import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.Hotplace;
import com.ssafy.bu0305.model.dto.MapPointsResult;
import com.ssafy.bu0305.model.dto.PageResponse;
import com.ssafy.bu0305.model.dto.PlaceSearch;
import com.ssafy.bu0305.model.dto.SearchCondition;

/** 관광지 조회 (F101 ~ F103) */
public interface AttractionService {

    PageResponse<Attraction> search(SearchCondition cond);

    /** 지도 범위 안의 장소 점 (최대 500개, 범위가 너무 넓으면 조회하지 않는다) */
    MapPointsResult mapPoints(SearchCondition cond);

    Attraction getAttraction(int no);

    List<Attraction> getRecommendations(int size);

    /** AI 도구 : 낱말이 이름이나 설명에 들어 있는 곳. words 가 비면 지역·유형에서 인기순으로 고른다 */
    List<Attraction> searchByWords(Integer sidoCode, Integer gugunCode, Integer contentTypeId, List<String> words,
            int size);

    /** AI 도구 : 낱말 묶음으로 찾기. 구군·유형 조건을 푼 곳까지 좋은 순서로 준다 */
    List<Attraction> searchPlaces(PlaceSearch cond);

    /** AI 도구 : 이름이 names 중 하나와 겹치는 곳 (띄어쓰기 무시). sidoCodes 가 비면 전국 */
    List<Attraction> findByNames(List<Integer> sidoCodes, List<String> names);

    /** 목록 조회 결과에는 설명이 없어, 비어 있는 설명을 한 번에 채운다 */
    void fillOverviews(List<Attraction> items);

    /** 반경 5km 안의 다른 관광지 (거리순) */
    List<Attraction> nearbyAttractions(int no, int size);

    /** 반경 5km 안의 회원 핫플 (거리순) */
    List<Hotplace> nearbyHotplaces(int no, int size);
}
