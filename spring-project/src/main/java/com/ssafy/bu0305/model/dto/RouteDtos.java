package com.ssafy.bu0305.model.dto;

import java.util.List;

/** 길 최적화 API 요청·응답 (/api/routes/**) */
public final class RouteDtos {

    private RouteDtos() {
    }

    /** 위경도 */
    public record Point(double lat, double lng) {
    }

    /** 구간 하나 : 이동 수단은 이미 정해진 값 (CAR, TRANSIT, WALK) */
    public record LegRequest(Point from, Point to, String mode) {
    }

    public record LegsRequest(List<LegRequest> legs) {
    }

    /**
     * 구간 결과. path 는 [위도, 경도] 목록 (추정이면 출발·도착 두 점).
     * mode 는 실제로 쓴 수단 (대중교통 경로가 없을 만큼 가까우면 WALK 로 바뀔 수 있다)
     */
    public record RouteLeg(String mode, int minutes, int meters, Integer fare, List<double[]> path, boolean estimated) {
    }

    public record LegsResponse(List<RouteLeg> legs, boolean live) {
    }

    /** 최적화할 장소 : 좌표가 없거나 pinned 면 제자리 고정. visitTime 은 "HH:mm" (있는 장소끼리 시각 순서 유지) */
    public record Stop(Double lat, Double lng, boolean pinned, String visitTime) {
    }

    /** mode = 블록 이동 수단, autoWalk = 가까운 구간은 도보 */
    public record OptimizeRequest(String mode, Boolean autoWalk, List<Stop> stops) {
    }

    /** order : 새 순서의 원래 인덱스. before/afterMin : 추정 총 이동 시간(분) */
    public record OptimizeResult(List<Integer> order, int beforeMin, int afterMin, boolean exact) {
    }
}
