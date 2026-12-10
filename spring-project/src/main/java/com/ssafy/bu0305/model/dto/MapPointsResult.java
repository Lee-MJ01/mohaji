package com.ssafy.bu0305.model.dto;

import java.util.List;

/**
 * 지도 범위 안의 관광지 점 모음.
 * truncated : 범위 안에 장소가 더 있어 인기순 상위만 담았다 / tooWide : 지도를 너무 넓게 봐서 조회하지 않았다
 */
public record MapPointsResult(List<MapPoint> items, boolean truncated, boolean tooWide, Integer total) {

    public static MapPointsResult wide() {
        return new MapPointsResult(List.of(), false, true, null);
    }
}
