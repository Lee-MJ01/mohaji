package com.ssafy.bu0305.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** 프론트 utils/route.js estimate 와 같은 값 (route.spec.js 에 같은 사례) */
class TravelEstimatorTest {

    @Test
    void 수단별_추정_시간() {
        assertEquals(17, TravelEstimator.minutes(1, "WALK"));     // 1.25km / 4.5km/h = 16.7분
        assertEquals(9, TravelEstimator.minutes(1, "CAR"));       // 1.35km / 25km/h = 3.2분 + 5
        assertEquals(13, TravelEstimator.minutes(1, "TRANSIT"));  // 1.3km / 18km/h = 4.3분 + 8
        assertEquals(58, TravelEstimator.minutes(30, "CAR"));     // 5km 12분 + 15km 22.5분 + 20.5km 17.6분 + 5
        assertEquals(127, TravelEstimator.minutes(42, "TRANSIT")); // 20km 66.7분 + 34.6km 51.9분 + 8
        // 장거리 고속도로 보정: 서울→부산(직선 약 325km → 도로 439km) 90km/h 기준 약 5시간(298분)
        int seoulToBusan = TravelEstimator.minutes(325, "CAR");
        assertTrue(seoulToBusan >= 270 && seoulToBusan <= 330, "장거리 자동차 추정: " + seoulToBusan);
    }

    @Test
    void 멀수록_시간이_줄지_않는다() {
        for (String mode : new String[] { "WALK", "CAR", "TRANSIT" }) {
            for (int i = 1; i < 4000; i++) {
                assertTrue(TravelEstimator.minutes(i / 10.0, mode) >= TravelEstimator.minutes((i - 1) / 10.0, mode), mode + " " + i / 10.0);
            }
        }
    }

    @Test
    void 가까우면_도보() {
        assertEquals("WALK", TravelEstimator.modeFor(0.8, "CAR", true));
        assertEquals("CAR", TravelEstimator.modeFor(0.81, "CAR", true));
        assertEquals("CAR", TravelEstimator.modeFor(0.3, "CAR", false));
        assertTrue(TravelEstimator.meters(1, "WALK") == 1250);
    }
}
