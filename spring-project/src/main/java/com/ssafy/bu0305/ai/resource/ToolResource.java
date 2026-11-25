package com.ssafy.bu0305.ai.resource;

import java.util.Map;

/** Tool 실행 결과 1건 = LLM 에게 줄 근거 자료 (Resource) */
public record ToolResource(String tool, Map<String, Object> input, boolean success, String message, Object data) {
}
