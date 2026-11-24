package com.ssafy.bu0305.util;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.util.SunTimeCalculator.SunTimes;

/** 한국천문연구원 발표값과 ±2분 이내인지 검증 */
class SunTimeCalculatorTest {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private void assertNear(LocalTime expected, LocalTime actual) {
        long diff = Math.abs(Duration.between(expected, actual).toMinutes());
        assertTrue(diff <= 2, "기대 " + expected + " / 실제 " + actual);
    }

    @Test
    void 서울_동지() {
        SunTimes t = SunTimeCalculator.calc(37.5665, 126.9780, LocalDate.of(2026, 12, 22), SEOUL);
        assertNear(LocalTime.of(7, 44), t.sunrise());
        assertNear(LocalTime.of(17, 18), t.sunset());
    }

    @Test
    void 서울_하지() {
        SunTimes t = SunTimeCalculator.calc(37.5665, 126.9780, LocalDate.of(2026, 6, 21), SEOUL);
        assertNear(LocalTime.of(5, 12), t.sunrise());
        assertNear(LocalTime.of(19, 57), t.sunset());
    }

    @Test
    void 성산일출봉_새해() {
        SunTimes t = SunTimeCalculator.calc(33.4581, 126.9415, LocalDate.of(2027, 1, 1), SEOUL);
        assertNear(LocalTime.of(7, 37), t.sunrise());
        assertNear(LocalTime.of(17, 35), t.sunset());
    }

    @Test
    void 낮의_길이는_일몰_빼기_일출() {
        SunTimes t = SunTimeCalculator.calc(37.5665, 126.9780, LocalDate.of(2026, 12, 22), SEOUL);
        long minutes = t.dayLength().toMinutes();
        assertTrue(minutes >= 570 && minutes <= 578, "낮 길이(분) " + minutes);
    }
}
