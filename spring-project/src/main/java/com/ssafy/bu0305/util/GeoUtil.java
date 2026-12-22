package com.ssafy.bu0305.util;

/** 위경도 거리 계산 (하버사인) */
public final class GeoUtil {

    private static final double EARTH_KM = 6371.0;

    private GeoUtil() {
    }

    /** 공유 캐시의 키와 외부 조회에 같은 좌표를 쓴다 */
    public static double round(double value, int scale) {
        return Math.round(value * scale) / (double) scale;
    }

    public static int meters(double lat1, double lng1, double lat2, double lng2) {
        return (int) Math.round(km(lat1, lng1, lat2, lng2) * 1000);
    }

    /** 두 지점 사이의 직선거리(km) */
    public static double km(double lat1, double lng1, double lat2, double lng2) {
        double r = Math.PI / 180;
        double x = Math.pow(Math.sin((lat2 - lat1) * r / 2), 2)
                + Math.cos(lat1 * r) * Math.cos(lat2 * r) * Math.pow(Math.sin((lng2 - lng1) * r / 2), 2);
        return 2 * EARTH_KM * Math.asin(Math.sqrt(x));
    }
}
