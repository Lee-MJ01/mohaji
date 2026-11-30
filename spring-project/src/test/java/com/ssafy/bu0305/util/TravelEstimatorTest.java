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
        assertEquals(46, TravelEstimator.minutes(30, "CAR"));     // 40.5km / 60km/h = 40.5분 + 5
    }

    @Test
    void 가까우면_도보() {
        assertEquals("WALK", TravelEstimator.modeFor(0.8, "CAR", true));
        assertEquals("CAR", TravelEstimator.modeFor(0.81, "CAR", true));
        assertEquals("CAR", TravelEstimator.modeFor(0.3, "CAR", false));
        assertTrue(TravelEstimator.meters(1, "WALK") == 1250);
    }
}
