package com.ssafy.bu0305.ai.client;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.ai.resource.ToolResource;
import com.ssafy.bu0305.ai.resource.ToolResources;
import com.ssafy.bu0305.ai.resource.dto.AttractionInfo;
import com.ssafy.bu0305.ai.resource.dto.ChargerSummary;
import com.ssafy.bu0305.ai.resource.dto.WeatherInfo;
import com.ssafy.bu0305.model.dto.DailyWeather;

import tools.jackson.databind.json.JsonMapper;

/** 템플릿 답변과 근거 자료 JSON */
class FallbackAnswerFormatterTest {

    private final FallbackAnswerFormatter formatter = new FallbackAnswerFormatter();

    private static AttractionInfo place(String title) {
        return new AttractionInfo(1, title, "관광지", "부산", "해운대구", "주소", 35.1, 129.1, "개요");
    }

    @Test
    void 자료를_줄글로_정리하고_건너뜀을_안내한다() {
        ToolResources res = new ToolResources();
        res.add(new ToolResource("searchAttractions", Map.of(), true, "2곳",
                List.of(place("해운대해수욕장"), place("광안리"))));
        res.add(new ToolResource("getWeatherForecast", Map.of(), true, "1일 예보", new WeatherInfo(true, null,
                List.of(new DailyWeather(LocalDate.of(2026, 11, 26), -2, 5, 10, "01d", "맑음")))));
        res.add(new ToolResource("findEvChargers", Map.of(), true, "4곳", new ChargerSummary(4, 3, List.of())));

        String text = formatter.format(res, List.of("내 관심 지역 조회 : 로그인이 필요해요"));

        assertThat(text).contains("관광지 2곳").contains("해운대해수욕장, 광안리");
        assertThat(text).contains("11-26").contains("-2~5℃").contains("맑음");
        assertThat(text).contains("충전소 4곳(사용 가능 3곳)");
        assertThat(text).contains("로그인이 필요해요");
    }

    @Test
    void 날씨_키가_없으면_안내_문구를_그대로() {
        ToolResources res = new ToolResources();
        res.add(new ToolResource("getWeatherForecast", Map.of(), true, "",
                new WeatherInfo(false, "날씨는 API 키 설정 후 볼 수 있어요.", List.of())));

        assertThat(formatter.format(res, List.of())).contains("API 키 설정");
    }

    @Test
    void 실패한_조회와_빈_결과를_구분해_알린다() {
        ToolResources res = new ToolResources();
        res.add(new ToolResource("getMyProfile", Map.of(), false, "로그인이 필요해요", null));
        res.add(new ToolResource("searchAttractions", Map.of(), true, "0곳", List.of()));

        String text = formatter.format(res, List.of());

        assertThat(text).contains("조회하지 못했어요").contains("결과가 없어요");
    }

    @Test
    void 자료_JSON은_날짜를_문자열로_직렬화한다() {
        ToolResources res = new ToolResources();
        res.add(new ToolResource("getWeatherForecast", Map.of("latitude", 35.1), true, "", new WeatherInfo(true, null,
                List.of(new DailyWeather(LocalDate.of(2026, 11, 26), -2, 5, 10, "01d", "맑음")))));

        String json = res.toPromptJson(JsonMapper.builder().build());

        assertThat(json).contains("\"2026-11-26\"").contains("getWeatherForecast");
    }

    @Test
    void 자료_JSON은_4000자를_넘으면_잘린다() {
        ToolResources res = new ToolResources();
        res.add(new ToolResource("searchAttractions", Map.of(), true, "", "가".repeat(6000)));

        String json = res.toPromptJson(JsonMapper.builder().build());

        assertThat(json).endsWith("...(생략)");
        assertThat(json.length()).isLessThanOrEqualTo(4000 + "...(생략)".length());
    }
}
