package com.ssafy.bu0305.ai.planner;

import static com.ssafy.bu0305.ai.planner.ToolName.EV_CHARGERS;
import static com.ssafy.bu0305.ai.planner.ToolName.MY_PLANS;
import static com.ssafy.bu0305.ai.planner.ToolName.MY_PROFILE;
import static com.ssafy.bu0305.ai.planner.ToolName.NEARBY_PLACES;
import static com.ssafy.bu0305.ai.planner.ToolName.NEWS;
import static com.ssafy.bu0305.ai.planner.ToolName.SEARCH_ATTRACTIONS;
import static com.ssafy.bu0305.ai.planner.ToolName.WEATHER;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.config.AiProperties;

import lombok.RequiredArgsConstructor;

/** 질문 의도 → Tool 호출 계획 : 순서 명시, 의존성 확인, 불필요한 호출 방지, 최대 호출 수 제한 (규칙 기반) */
@Component
@RequiredArgsConstructor
public class ToolPlanner {

    private final AiProperties aiProps;

    public ExecutionPlan plan(TravelIntent i, boolean loggedIn) {
        EnumSet<ToolName> want = EnumSet.noneOf(ToolName.class);
        List<String> skipped = new ArrayList<>();

        if (i.useMyRegion() && isBlank(i.region())) {
            if (loggedIn) {
                want.add(MY_PROFILE);
            } else {
                skipped.add("내 관심 지역 조회 : 로그인이 필요해요");
            }
        }
        if (i.wantMyPlans()) {
            if (loggedIn) {
                want.add(MY_PLANS);
            } else {
                skipped.add("내 여행 계획 조회 : 로그인이 필요해요");
            }
        }

        boolean needsPlace = i.wantWeather() || i.wantChargers() || i.wantNearby();
        boolean hasWhere = !isBlank(i.region()) || !isBlank(i.keyword()) || want.contains(MY_PROFILE);
        if ((i.wantAttractions() || needsPlace) && (hasWhere || !isBlank(i.contentType()))) {
            want.add(SEARCH_ATTRACTIONS);
        } else if (needsPlace) {
            skipped.add("날씨·충전소·주변 조회 : 어느 장소인지 알 수 없어요");
        }
        if (want.contains(SEARCH_ATTRACTIONS)) {
            if (i.wantWeather()) {
                want.add(WEATHER);
            }
            if (i.wantChargers()) {
                want.add(EV_CHARGERS);
            }
            if (i.wantNearby()) {
                want.add(NEARBY_PLACES);
            }
        }
        if (i.wantNews()) {
            want.add(NEWS);
        }

        // EnumSet 순서 = 실행 순서. 최대 호출 수를 넘는 단계는 건너뛴다
        List<PlanStep> steps = new ArrayList<>();
        int max = aiProps.maxToolCalls() > 0 ? aiProps.maxToolCalls() : Integer.MAX_VALUE;
        for (ToolName tool : want) {
            if (steps.size() >= max) {
                skipped.add(tool.label() + " : 최대 호출 수 초과");
                continue;
            }
            steps.add(new PlanStep(tool, reason(tool, i)));
        }
        return new ExecutionPlan(steps, skipped);
    }

    private static String reason(ToolName tool, TravelIntent i) {
        return switch (tool) {
            case MY_PROFILE -> "내 관심 지역을 알아야 해서";
            case MY_PLANS -> "내 여행 계획을 물어서";
            case SEARCH_ATTRACTIONS -> "장소(좌표·번호)를 정하기 위해";
            case NEARBY_PLACES -> "검색한 첫 장소의 주변을 보기 위해";
            case WEATHER -> "검색한 첫 장소의 좌표로 날씨를 보기 위해";
            case EV_CHARGERS -> "검색한 첫 장소의 좌표로 충전소를 찾기 위해";
            case NEWS -> "여행 소식을 물어서";
        };
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
