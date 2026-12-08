package com.ssafy.bu0305.ai.recommend;

import java.util.List;

/** 화면 속 AI 추천 요청 (관광지 찾기·편집기·여행방 공용) */
public record RecommendRequest(
        String query,
        String page,
        Integer sidoCode,
        Integer gugunCode,
        Bounds bounds,
        Double nearLat,
        Double nearLng,
        List<Integer> excludeNos,
        String contextNote,
        Integer limit) {

    /** 지도 화면 범위 (위·경도 차 6도 이하일 때만 적용) */
    public record Bounds(Double minLat, Double maxLat, Double minLng, Double maxLng) {

        public boolean isValid() {
            return validSpan(minLat, maxLat, 90) && validSpan(minLng, maxLng, 180);
        }

        private static boolean validSpan(Double min, Double max, int limit) {
            return min != null && max != null && min >= -limit && max <= limit && min <= max && max - min <= 6;
        }
    }
}
