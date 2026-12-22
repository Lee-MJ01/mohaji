package com.ssafy.bu0305.model.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.ssafy.bu0305.config.EnjoyTripProperties;
import com.ssafy.bu0305.config.RequestBudget;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.DailyWeather;
import com.ssafy.bu0305.model.dto.OwmForecast;
import com.ssafy.bu0305.model.dto.WeatherResponse;

class WeatherServiceImplTest {

    @Test
    void 한국_범위_밖_좌표와_NaN은_400이다() {
        var props = new EnjoyTripProperties(new EnjoyTripProperties.Api("", "", false),
                new EnjoyTripProperties.Upload("./uploads"));
        var service = new WeatherServiceImpl(null, props, new RequestBudget(Clock.systemUTC()));
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class,
                () -> service.forecast(41, 127)).getStatus());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class,
                () -> service.forecast(37, 122)).getStatus());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class,
                () -> service.forecast(Double.NaN, 127)).getStatus());
    }

    private OwmForecast.Item item(String utc, double min, double max, double pop, String icon) {
        return new OwmForecast.Item(utc, new OwmForecast.Main(min, max),
                List.of(new OwmForecast.W(icon, "설명 " + icon)), pop);
    }

    @Test
    void 키가_없으면_unavailable_이고_외부_호출을_하지_않는다() {
        EnjoyTripProperties props = new EnjoyTripProperties(
                new EnjoyTripProperties.Api("", "", false), new EnjoyTripProperties.Upload("./uploads"));
        WeatherServiceImpl service = new WeatherServiceImpl(null, props,
                new RequestBudget(Clock.systemUTC())); // RestClient 가 null 이어도 호출되지 않아야 한다

        WeatherResponse res = service.forecast(37.5, 127.0);

        assertFalse(res.available());
        assertTrue(res.days().isEmpty());
        assertEquals("지금은 날씨를 볼 수 없어요.", res.message());
    }

    @Test
    void 세시간_단위_데이터를_한국_날짜별로_요약한다() {
        // UTC 00:00 = 한국 09:00, UTC 03:00 = 한국 12:00, UTC 15:00 = 한국 다음 날 00:00
        OwmForecast forecast = new OwmForecast(List.of(
                item("2026-11-25 00:00:00", 2.4, 5.6, 0.1, "04d"),
                item("2026-11-25 03:00:00", 4.0, 9.4, 0.3, "01d"),
                item("2026-11-25 09:00:00", -1.2, 3.0, 0.8, "10n"),
                item("2026-11-25 15:00:00", -3.0, 1.0, 0.0, "13n")));

        WeatherResponse res = WeatherServiceImpl.summarize(forecast);

        assertTrue(res.available());
        assertEquals(2, res.days().size());
        DailyWeather d1 = res.days().get(0);
        assertEquals(LocalDate.of(2026, 11, 25), d1.date());
        assertEquals(-1, d1.min());          // min(2.4, 4.0, -1.2) 반올림
        assertEquals(9, d1.max());           // max(5.6, 9.4, 3.0) 반올림
        assertEquals(80, d1.pop());          // 최대 강수확률 0.8 → 80%
        assertEquals("01d", d1.icon());      // 현지 12시에 가장 가까운 항목
        assertEquals(LocalDate.of(2026, 11, 26), res.days().get(1).date());
        assertEquals("13n", res.days().get(1).icon());
    }

    @Test
    void 최대_5일까지만_돌려준다() {
        List<OwmForecast.Item> items = new java.util.ArrayList<>();
        for (int d = 1; d <= 8; d++) {
            items.add(item(String.format("2026-11-%02d 03:00:00", d), 1, 2, 0, "01d"));
        }

        assertEquals(5, WeatherServiceImpl.summarize(new OwmForecast(items)).days().size());
    }

    @Test
    void 키가_없어도_mock_모드면_샘플_5일을_돌려준다() {
        EnjoyTripProperties props = new EnjoyTripProperties(
                new EnjoyTripProperties.Api("", "", true), new EnjoyTripProperties.Upload("./uploads"));

        WeatherResponse res = new WeatherServiceImpl(null, props,
                new RequestBudget(Clock.systemUTC())).forecast(37.5, 127.0);

        assertTrue(res.available());
        assertEquals(5, res.days().size());
        assertEquals("예시 날씨", res.message());
    }
}
