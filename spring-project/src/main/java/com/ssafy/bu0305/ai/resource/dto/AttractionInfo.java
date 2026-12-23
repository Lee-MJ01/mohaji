package com.ssafy.bu0305.ai.resource.dto;

import com.ssafy.bu0305.model.dto.Attraction;

/** LLM 에게 줄 관광지 정보 (필요한 필드만, 개요는 300자 컷). note 는 요청과 다른 조건으로 고른 이유 */
public record AttractionInfo(int no, String title, String type, String sido, String gugun, String addr, Double lat,
        Double lng, String overview, String note) {

    private static final int OVERVIEW_MAX = 300;

    public AttractionInfo(int no, String title, String type, String sido, String gugun, String addr, Double lat,
            Double lng, String overview) {
        this(no, title, type, sido, gugun, addr, lat, lng, overview, null);
    }

    public static AttractionInfo from(Attraction a) {
        return from(a, null);
    }

    public static AttractionInfo from(Attraction a, String note) {
        String overview = a.getOverview();
        if (overview != null && overview.length() > OVERVIEW_MAX) {
            overview = overview.substring(0, OVERVIEW_MAX) + "…";
        }
        return new AttractionInfo(a.getNo(), a.getTitle(), a.getContentTypeName(), a.getSidoName(),
                a.getGugunName(), a.getAddr1(), a.getLatitude(), a.getLongitude(), overview, note);
    }
}
