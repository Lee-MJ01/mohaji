package com.ssafy.bu0305.util;

/**
 * 직선거리로 이동 시간 추정 (API 키가 없을 때, 그리고 순서 최적화의 비용 행렬).
 * 도로 보정계수 × 직선거리 ÷ 수단별 속도 + 고정 시간. 프론트 utils/route.js 와 같은 식.
 */
public final class TravelEstimator {

    /** "가까우면 도보" 기준 (직선 800m) */
    public static final double AUTO_WALK_KM = 0.8;

    /** 도로 거리 구간별 { 여기까지 km, 속도 km/h }. 구간마다 따로 더해 거리가 늘면 시간도 반드시 늘어난다 */
    private static final double[][] CAR_BANDS = { { 5, 25 }, { 20, 40 }, { 60, 70 }, { 150, 90 }, { Double.MAX_VALUE, 100 } };
    /** 시내 18km/h, 20km 를 넘는 부분은 급행·시외 노선 속도 */
    private static final double[][] TRANSIT_BANDS = { { 20, 18 }, { Double.MAX_VALUE, 40 } };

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
            case "CAR" -> banded(road, CAR_BANDS) + 5;             // + 주차·출발
            default -> banded(road, TRANSIT_BANDS) + 8;            // 대중교통 + 대기·환승
        };
        return Math.max(1, (int) Math.ceil(min));
    }

    private static double banded(double road, double[][] bands) {
        double min = 0;
        double from = 0;
        for (double[] band : bands) {
            if (road <= from) {
                break;
            }
            min += (Math.min(road, band[0]) - from) / band[1] * 60;
            from = band[0];
        }
        return min;
    }

    private static double factor(String mode) {
        return switch (mode) {
            case "WALK" -> 1.25;
            case "CAR" -> 1.35;
            default -> 1.3;
        };
    }
}
