package com.ssafy.bu0305.ai.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** application.properties 의 enjoytrip.ai.* (GMS 키 유무, 모델명, 입력·호출 제한) */
@ConfigurationProperties(prefix = "enjoytrip.ai")
public record AiProperties(String apiKey, String model, int maxInputLength, int maxToolCalls,
        int rateLimitPerMinute) {

    /** 키가 있어야 LLM 을 부른다. 없으면 planner 규칙 모드만 */
    public boolean available() {
        return apiKey != null && !apiKey.isBlank();
    }
}
