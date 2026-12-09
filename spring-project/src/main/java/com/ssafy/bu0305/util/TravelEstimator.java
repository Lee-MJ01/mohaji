package com.ssafy.bu0305.util;

/**
 * 직선거리로 이동 시간 추정 (API 키가 없을 때, 그리고 순서 최적화의 비용 행렬).
 * 도로 보정계수 × 직선거리 ÷ 수단별 속도 + 고정 시간. 프론트 utils/route.js 와 같은 식.
 */
public final class TravelEstimator {

    /** "가까우면 도보" 기준 (직선 800m) */
    public static final double AUTO_WALK_KM = 0.8;

    private TravelEstimator() {
    }

    /** autoWalk 이면 가까운 구간은 도보 */
    public static String modeFor(double km, String mode, boolean autoWalk) {
        return autoWalk && km <= AUTO_WALK_KM ? "WALK" : mode;
    }

    public static int meters(double km, String mode) {
        return (int) Math.round(km * factor(mode) * 1000);
    }

    public static int minutes(double km, String mode) {
        double road = km * factor(mode);
        double min = switch (mode) {
            case "WALK" -> road / 4.5 * 60;
            // 단거리 시내(25~40) · 근교(60) · 간선(75) · 장거리 고속도로(90km/h)
            case "CAR" -> road / (road < 5 ? 25 : road < 20 ? 40 : road < 60 ? 60 : road < 150 ? 75 : 90) * 60 + 5;
            default -> road / 18 * 60 + 8;                                     // 대중교통 + 대기·환승
        };
        return Math.max(1, (int) Math.ceil(min));
    }

    private static double factor(String mode) {
        return switch (mode) {
            case "WALK" -> 1.25;
            case "CAR" -> 1.35;
            default -> 1.3;
        };
    }
}
