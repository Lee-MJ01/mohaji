package com.ssafy.bu0305.ai.resource.dto;

import com.ssafy.bu0305.model.dto.Attraction;

/** LLM 에게 줄 관광지 정보 (필요한 필드만, 개요는 120자 컷) */
public record AttractionInfo(int no, String title, String type, String sido, String gugun, String addr, Double lat,
        Double lng, String overview) {

    private static final int OVERVIEW_MAX = 120;

    public static AttractionInfo from(Attraction a) {
        String overview = a.getOverview();
        if (overview != null && overview.length() > OVERVIEW_MAX) {
            overview = overview.substring(0, OVERVIEW_MAX) + "…";
        }
        return new AttractionInfo(a.getNo(), a.getTitle(), a.getContentTypeName(), a.getSidoName(),
                a.getGugunName(), a.getAddr1(), a.getLatitude(), a.getLongitude(), overview);
    }
}
