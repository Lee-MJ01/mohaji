package com.ssafy.bu0305.ai.recommend;

import java.util.List;

/** 화면 속 AI 추천 응답. kind 가 PLACE 가 아니면 items 는 비어 있고 message 를 그대로 보여 준다 */
public record RecommendResponse(String message, List<Pick> items, boolean ai, Kind kind) {

    public enum Kind {
        /** 장소 추천 (맞는 곳이 없어 비어 있을 수도 있다) */
        PLACE,
        /** 인사·감사에 대한 대답 */
        TALK,
        /** 날씨·일정처럼 AI 여행 도우미(/ai)가 답할 여행 질문 */
        HELP,
        /** 여행과 무관한 질문 */
        OFF_TOPIC,
        /** AI 를 못 쓰는 동안 무엇을 찾는지 알 수 없는 질문 */
        UNCLEAR
    }

    static RecommendResponse notice(Kind kind, String message, boolean ai) {
        return new RecommendResponse(message, List.of(), ai, kind);
    }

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
