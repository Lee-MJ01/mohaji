package com.ssafy.bu0305.ai.planner;

import java.util.EnumSet;
import java.util.Set;

/** Planner 가 다루는 Tool 단계. 선언 순서 = 실행 순서 (앞 결과가 뒤 입력이 된다) */
public enum ToolName {
    MY_PROFILE("내 관심 지역 조회"), MY_PLANS("내 여행 계획 조회"), SEARCH_ATTRACTIONS("관광지 검색"), NEARBY_PLACES("주변 장소 조회"),
    WEATHER("날씨 조회"), EV_CHARGERS("충전소 조회"), NEWS("여행 뉴스 검색");

    private final String label;

    ToolName(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** 이 단계가 필요로 하는 앞 단계 */
    public Set<ToolName> dependsOn() {
        return switch (this) {
            case NEARBY_PLACES, WEATHER, EV_CHARGERS -> EnumSet.of(SEARCH_ATTRACTIONS);
            default -> EnumSet.noneOf(ToolName.class);
        };
    }
}
