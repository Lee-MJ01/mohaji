package com.ssafy.bu0305.ai.tool;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;

/** Tool 정의(F1203 책임 분리 검증) : 이름·설명이 있고, ToolContext 와 회원 식별자는 LLM 입력 스키마에 없다 */
class ToolDefinitionTest {

    private final List<Object> tools = List.of(new MemberTool(null, null, null), new AttractionTool(null, null),
            new WeatherTool(null), new EvChargerTool(null), new NewsTool(null, null), new ItineraryTool(null),
            new HotplaceTool(null, null), new ReviewTool(null), new NewsIssueTool(null, null, null),
            new RouteTool(null, null, null), new ParkingTool(null, null, null));

    @Test
    void 모든_Tool은_이름과_설명이_있다() {
        List<String> names = new java.util.ArrayList<>();
        for (Object tool : tools) {
            for (ToolCallback cb : ToolCallbacks.from(tool)) {
                names.add(cb.getToolDefinition().name());
                assertThat(cb.getToolDefinition().name()).isNotBlank();
                assertThat(cb.getToolDefinition().description()).isNotBlank();
            }
        }
        assertThat(names).hasSize(15).containsExactlyInAnyOrder("getMyProfile", "getMyPlans", "getMyTaste", "searchAttractions", "checkPlaces",
                "getNearbyPlaces", "getWeatherForecast", "findEvChargers", "searchTravelNews", "planItinerary",
                "findHotplaces", "searchReviews", "findNewsIssues", "getTravelTime", "findParking");
    }

    @Test
    void 일정_Tool_설명은_시도_구군과_날짜_미정_작성을_안내한다() {
        ToolCallback cb = ToolCallbacks.from(new ItineraryTool(null))[0];
        assertThat(cb.getToolDefinition().description()).contains("시도 + 구군").contains("강원 강릉시")
                .contains("날짜를 모르면 묻지 말고", "nights(박 수)", "지어내지");
    }

    @Test
    void ToolContext는_입력_스키마에_나오지_않는다() {
        for (Object tool : tools) {
            for (ToolCallback cb : ToolCallbacks.from(tool)) {
                String schema = cb.getToolDefinition().inputSchema();
                assertThat(schema).doesNotContain("ctx").doesNotContain("ToolContext");
            }
        }
    }

    @Test
    void 회원_Tool은_사용자_아이디를_입력으로_받지_않는다() {
        for (ToolCallback cb : ToolCallbacks.from(new MemberTool(null, null, null))) {
            assertThat(cb.getToolDefinition().inputSchema()).doesNotContainIgnoringCase("userId");
        }
    }

    @Test
    void 날씨_Tool은_위도_경도를_입력으로_받는다() {
        ToolCallback cb = ToolCallbacks.from(new WeatherTool(null))[0];
        assertThat(cb.getToolDefinition().name()).isEqualTo("getWeatherForecast");
        assertThat(cb.getToolDefinition().inputSchema()).contains("latitude").contains("longitude");
    }
}
