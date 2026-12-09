package com.ssafy.bu0305.model.service;

import java.util.List;
import java.util.Map;

import com.ssafy.bu0305.model.dto.AttractionHours;

/** 관광지 영업시간·휴무일·브레이크타임 캐시 조회 (F4·D6) */
public interface AttractionHoursService {

    /** 단건 조회 : DB 캐시 우선, 없으면 관광공사 detailIntro2 로 채운다. 못 쓰면 조용히 available=false 반환 */
    AttractionHours getHours(int attractionNo);

    /** 여러 관광지 일괄 조회 (계획 편집기·보기용) : 정보가 있는 장소만 맵에 담아 돌려준다 */
    Map<Integer, AttractionHours> getHoursBatch(List<Integer> attractionNos);
}
