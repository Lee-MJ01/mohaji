package com.ssafy.bu0305.ai.resource;

import java.util.Map;

/** Tool 1회 실행 기록 (화면 타임라인·보고서 비교용) */
public record ToolCallRecord(int order, String tool, Map<String, Object> input, boolean success, String summary,
        long elapsedMs) {
}
