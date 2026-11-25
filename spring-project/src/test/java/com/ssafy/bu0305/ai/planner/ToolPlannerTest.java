package com.ssafy.bu0305.ai.planner;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.ai.config.AiProperties;

/** Planner : 순서·의존성·불필요 호출 방지·최대 호출 수 */
class ToolPlannerTest {

    private final ToolPlanner planner = new ToolPlanner(new AiProperties("", "m", 500, 6, 10));

    private static List<ToolName> tools(ExecutionPlan plan) {
        return plan.steps().stream().map(PlanStep::tool).toList();
    }

    @Test
    void S3_검색_다음에_주변_날씨_충전소_순서() {
        TravelIntent i = new TravelIntent("부산", "해운대", null, false, true, true, true, true, false, false);

        ExecutionPlan plan = planner.plan(i, false);

        assertThat(tools(plan)).containsExactly(ToolName.SEARCH_ATTRACTIONS, ToolName.NEARBY_PLACES, ToolName.WEATHER,
                ToolName.EV_CHARGERS);
        assertThat(plan.skipped()).isEmpty();
        assertThat(plan.stepNames().get(0)).startsWith("1. 관광지 검색");
    }

    @Test
    void S4_로그인하면_프로필_다음_검색_다음_날씨() {
        TravelIntent i = new TravelIntent(null, null, null, true, true, true, false, false, false, false);

        ExecutionPlan plan = planner.plan(i, true);

        assertThat(tools(plan)).containsExactly(ToolName.MY_PROFILE, ToolName.SEARCH_ATTRACTIONS, ToolName.WEATHER);
    }

    @Test
    void S6_비로그인이면_프로필과_날씨를_모두_건너뛴다() {
        TravelIntent i = new TravelIntent(null, null, null, true, false, true, false, false, false, false);

        ExecutionPlan plan = planner.plan(i, false);

        assertThat(plan.steps()).isEmpty();
        assertThat(plan.skipped()).anyMatch(s -> s.contains("내 관심 지역") && s.contains("로그인"));
        assertThat(plan.skipped()).anyMatch(s -> s.contains("날씨") && s.contains("어느 장소"));
    }

    @Test
    void 장소_없는_날씨_질문은_호출하지_않는다() {
        TravelIntent i = new TravelIntent(null, null, null, false, false, true, false, false, false, false);

        ExecutionPlan plan = planner.plan(i, true);

        assertThat(plan.steps()).isEmpty();
        assertThat(plan.skipped()).hasSize(1);
    }

    @Test
    void S5_독립_Tool_2개() {
        TravelIntent i = new TravelIntent(null, "강릉", null, false, true, false, false, false, true, false);

        assertThat(tools(planner.plan(i, false))).containsExactly(ToolName.SEARCH_ATTRACTIONS, ToolName.NEWS);
    }

    @Test
    void S7_관련_없는_질문은_단계가_0() {
        TravelIntent i = new TravelIntent(null, null, null, false, false, false, false, false, false, false);

        ExecutionPlan plan = planner.plan(i, true);

        assertThat(plan.steps()).isEmpty();
        assertThat(plan.skipped()).isEmpty();
    }

    @Test
    void 최대_호출_수를_넘는_단계는_건너뛴다() {
        ToolPlanner limited = new ToolPlanner(new AiProperties("", "m", 500, 2, 10));
        TravelIntent i = new TravelIntent("부산", "해운대", null, false, true, true, true, true, true, false);

        ExecutionPlan plan = limited.plan(i, false);

        assertThat(plan.steps()).hasSize(2);
        assertThat(plan.skipped()).anyMatch(s -> s.contains("최대 호출 수 초과"));
    }

    @Test
    void 비로그인_내_계획은_건너뛴다() {
        TravelIntent i = new TravelIntent(null, null, null, false, false, false, false, false, false, true);

        ExecutionPlan plan = planner.plan(i, false);

        assertThat(plan.steps()).isEmpty();
        assertThat(plan.skipped()).anyMatch(s -> s.contains("내 여행 계획"));
    }
}
