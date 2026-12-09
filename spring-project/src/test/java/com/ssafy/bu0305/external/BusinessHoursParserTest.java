package com.ssafy.bu0305.external;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;

import org.junit.jupiter.api.Test;

/** F4·D6: 한국관광공사 detailIntro2 영업시간·휴무 요일·브레이크타임 파서 단위 테스트 */
class BusinessHoursParserTest {

    @Test
    void parseClosedDays_정기_휴무_요일을_정확히_추출한다() {
        assertEquals(List.of("MON"), BusinessHoursParser.parseClosedDays("매주 월요일 휴관"));
        assertEquals(List.of("MON", "TUE"), BusinessHoursParser.parseClosedDays("매주 월·화요일 휴무"));
        assertEquals(List.of("MON", "TUE", "WED"), BusinessHoursParser.parseClosedDays("월~수 휴무"));
        assertEquals(List.of("SUN", "MON"), BusinessHoursParser.parseClosedDays("일, 월 휴무"));
        assertEquals(List.of("SUN", "SAT"), BusinessHoursParser.parseClosedDays("주말 휴관"));
        assertEquals(List.of("MON"), BusinessHoursParser.parseClosedDays("매월 첫째 주 월요일(공휴일인 경우 익일)"));
    }

    @Test
    void parseClosedDays_연중무휴와_날짜_오탐을_걸러낸다() {
        assertEquals(List.of(), BusinessHoursParser.parseClosedDays("연중무휴"));
        assertEquals(List.of(), BusinessHoursParser.parseClosedDays("휴무 없음"));
        assertEquals(List.of(), BusinessHoursParser.parseClosedDays("1월 1일, 설날·추석 당일"));
        assertEquals(List.of(), BusinessHoursParser.parseClosedDays("매월 1일 휴무"));
        assertEquals(List.of(), BusinessHoursParser.parseClosedDays("공휴일 휴무"));
        assertEquals(List.of(), BusinessHoursParser.parseClosedDays("월 1회 비정기 휴무"));
    }

    @Test
    void extractBreakTime_다양한_표기에서_브레이크타임을_정규화한다() {
        assertEquals("15:00~17:00", BusinessHoursParser.extractBreakTime("11:00 ~ 21:00 (브레이크타임 15:00 ~ 17:00)", null));
        assertEquals("14:30~16:30", BusinessHoursParser.extractBreakTime("영업 11:30-21:00 / 휴게시간 14:30-16:30", null));
        assertEquals("15:00~17:00", BusinessHoursParser.extractBreakTime("재료준비시간 오후 3시~5시", null));
        assertNull(BusinessHoursParser.extractBreakTime("09:00 ~ 18:00 (입장 마감 17:30)", null));
    }

    @Test
    void cleanHtml_태그와_줄바꿈을_정리한다() {
        assertEquals("09:00 ~ 18:00 / 하절기 09:00 ~ 19:00",
                BusinessHoursParser.cleanHtml("09:00 ~ 18:00<br/>하절기&nbsp;09:00 ~ 19:00<br>", 100));
    }
}
