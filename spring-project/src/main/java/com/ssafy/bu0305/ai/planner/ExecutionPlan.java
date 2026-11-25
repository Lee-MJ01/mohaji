package com.ssafy.bu0305.ai.planner;

import java.util.ArrayList;
import java.util.List;

/** Tool 호출 계획 : 실행할 단계(순서대로)와 부르지 않기로 한 단계(이유 포함) */
public record ExecutionPlan(List<PlanStep> steps, List<String> skipped) {

    /** 화면·로그용 "1. 관광지 검색 — 이유" */
    public List<String> stepNames() {
        List<String> names = new ArrayList<>();
        for (int i = 0; i < steps.size(); i++) {
            PlanStep s = steps.get(i);
            names.add((i + 1) + ". " + s.tool().label() + " — " + s.reason());
        }
        return names;
    }
}
