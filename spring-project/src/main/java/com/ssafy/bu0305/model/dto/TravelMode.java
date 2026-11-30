package com.ssafy.bu0305.model.dto;

/** 지역 블록 안 이동 수단 (계획 기본값 → 블록 → 구간 순으로 상속) */
public enum TravelMode {
    CAR, TRANSIT, WALK;

    /** null 은 "상속" 이라 허용한다 */
    public static boolean isValidOrNull(String v) {
        if (v == null) {
            return true;
        }
        for (TravelMode m : values()) {
            if (m.name().equals(v)) {
                return true;
            }
        }
        return false;
    }
}
