package com.ssafy.bu0305.ai.dto;

/** AI 초안 장소 1클릭 교체 후보 (LLM 호출 없이 근처 같은 종류 관광지 조회) */
public record DraftAlternative(
        int attractionNo,
        String name,
        String contentType,
        String addr,
        String image,
        Double lat,
        Double lng,
        double distanceKm) {
}
