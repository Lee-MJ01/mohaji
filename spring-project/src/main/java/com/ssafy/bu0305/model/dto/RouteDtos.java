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

    /** 경로 한 단계 : type = WALKING·SUBWAY·BUS, name = 노선(여러 개면 "472/9401"), from·to = 첫·마지막 정류장 */
    public record RouteStep(String type, String name, String from, String to, int minutes, int meters, Integer stops) {
    }

    /**
     * 한 구간의 경로 후보 하나 (이동 방법 고르기). label = "지하철"·"버스+지하철"·"추천"·"최단 경로" 등.
     * taxiFare 는 자동차 경로의 택시 예상 요금, transfers·walkMinutes·steps 는 대중교통만
     */
    public record RouteOption(String mode, String label, int minutes, int meters, Integer fare, Integer taxiFare,
            Integer transfers, Integer walkMinutes, List<RouteStep> steps, List<double[]> path, boolean estimated) {
    }

    public record OptionsRequest(Point from, Point to, String mode) {
    }

    public record OptionsResponse(List<RouteOption> options, boolean live) {
    }

    /** 최적화할 장소 : 좌표가 없거나 pinned 면 제자리 고정. visitTime 은 "HH:mm" (있는 장소끼리 시각 순서 유지) */
    public record Stop(Double lat, Double lng, boolean pinned, String visitTime) {
    }

    /**
     * mode = 블록 이동 수단, autoWalk = 가까운 구간은 도보.
     * start·end (선택) = 블록 앞뒤에 이미 정해진 위치 (앞 블록 마지막 장소·도착역 / 다음 출발역 등, Day 전체 최적화).
     * start 가 있으면 첫 장소도 옮길 수 있고, 이동 시간에 start→첫 장소 · 마지막 장소→end 가 더해진다
     */
    public record OptimizeRequest(String mode, Boolean autoWalk, List<Stop> stops, Point start, Point end) {
        public OptimizeRequest(String mode, Boolean autoWalk, List<Stop> stops) {
            this(mode, autoWalk, stops, null, null);
        }
    }

    /** order : 새 순서의 원래 인덱스. before/afterMin : 추정 총 이동 시간(분) */
    public record OptimizeResult(List<Integer> order, int beforeMin, int afterMin, boolean exact) {
    }
}
