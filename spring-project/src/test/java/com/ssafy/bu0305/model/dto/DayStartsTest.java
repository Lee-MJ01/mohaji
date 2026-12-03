package com.ssafy.bu0305.model.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

class DayStartsTest {

    @Test
    void 목록과_문자열을_오간다() {
        assertEquals("10:00,,08:30", DayStarts.toCsv(Arrays.asList("10:00", null, "08:30:00")));
        assertEquals(Arrays.asList("10:00", null, "08:30"), DayStarts.fromCsv("10:00,,08:30"));
    }

    @Test
    void 비거나_끝이_비면_자른다() {
        assertNull(DayStarts.toCsv(Arrays.asList(null, "", " ")));
        assertNull(DayStarts.toCsv(null));
        assertEquals(",09:00", DayStarts.toCsv(Arrays.asList(null, "09:00", null)));
        assertEquals(List.of(), DayStarts.fromCsv(null));
    }

    @Test
    void 잘못된_값은_빈_문자열_DB에서_읽을_때는_null() {
        assertEquals("", DayStarts.normalize("24:00"));
        assertEquals("", DayStarts.normalize("9:00"));
        assertEquals(Arrays.asList(null, "07:00"), DayStarts.fromCsv("x,07:00"));
    }
}
