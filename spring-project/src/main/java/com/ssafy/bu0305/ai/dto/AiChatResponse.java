package com.ssafy.bu0305.ai.dto;

import java.util.List;

import com.ssafy.bu0305.ai.client.ChatMode;
import com.ssafy.bu0305.ai.resource.ToolCallRecord;

/** AI 대화 응답 : 답변 + 근거가 된 Tool 실행 기록 + (planner) 계획·건너뜀 */
public record AiChatResponse(String mode, String answer, List<ToolCallRecord> toolCalls, List<String> plannedSteps,
        List<String> skippedSteps, boolean aiAvailable, long elapsedMs) {

    public static AiChatResponse of(ChatMode mode, String answer, List<ToolCallRecord> calls, List<String> planned,
            List<String> skipped, boolean aiAvailable, long start) {
        return new AiChatResponse(mode.name(), answer, calls, planned, skipped, aiAvailable,
                System.currentTimeMillis() - start);
    }

    /** 키가 없어 LLM 을 못 쓰는 single/agent 모드 안내 */
    public static AiChatResponse aiUnavailable(ChatMode mode, long start) {
        return of(mode, "AI 키(GMS_API_KEY)를 설정하면 쓸 수 있어요. 키 없이도 '플래너' 모드는 조회 결과를 보여 줘요.", List.of(), List.of(),
                List.of(), false, start);
    }
}
