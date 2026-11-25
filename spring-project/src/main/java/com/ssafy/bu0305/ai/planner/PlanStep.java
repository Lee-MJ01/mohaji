package com.ssafy.bu0305.ai.planner;

/** 계획의 한 단계 : 어떤 Tool 을 왜 부르는지 */
public record PlanStep(ToolName tool, String reason) {
}
