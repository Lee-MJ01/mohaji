package com.ssafy.bu0305.model.dto;

/** 관광지 추천 사진 : source 는 TOUR_API(관광공사) 또는 HOTPLACE(근처 회원 핫플) */
public record Photo(String url, String source, String title, Integer hotplaceId) {
}
