package com.ssafy.bu0305.ai.recommend;

import java.util.List;

/** 화면 속 AI 추천 응답 */
public record RecommendResponse(String message, List<Pick> items, boolean ai) {

    /** 추천 장소 1건 (화면 카드·지도 핀·일정 담기에 필요한 메타데이터 포함) */
    public record Pick(
            int attractionNo,
            String name,
            String contentType,
            String reason,
            String image,
            Double lat,
            Double lng,
            String addr,
            Integer contentTypeId,
            Integer areaCode,
            Integer siGunGuCode,
            String sidoName,
            String gugunName) {
    }
}
