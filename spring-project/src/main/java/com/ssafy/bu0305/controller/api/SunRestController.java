package com.ssafy.bu0305.controller.api;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Map;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.bu0305.util.SunTimeCalculator;
import com.ssafy.bu0305.util.SunTimeCalculator.SunTimes;

/** 일출·일몰 (F113) : 외부 API 없이 계산 */
@RestController
@RequestMapping("/api/sun")
public class SunRestController {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("HH:mm");

    @GetMapping
    public Map<String, Object> sun(@RequestParam double lat, @RequestParam double lng,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        SunTimes t = SunTimeCalculator.calc(lat, lng, date == null ? LocalDate.now(SEOUL) : date, SEOUL);
        return Map.of("sunrise", t.sunrise().format(HHMM), "sunset", t.sunset().format(HHMM),
                "dayLengthMinutes", t.dayLength().toMinutes());
    }
}
