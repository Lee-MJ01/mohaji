package com.ssafy.bu0305.ai.dto;

import com.ssafy.bu0305.ai.client.ChatMode;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** AI 대화 요청 : mode 가 SINGLE 이면 tool 키(member, attraction, weather, charger, news)를 함께 보낸다 */
public record AiChatRequest(
        @NotBlank(message = "질문을 입력해 주세요.") @Size(max = 500, message = "질문은 500자 이하로 입력해 주세요.") String message,
        @NotNull(message = "모드를 선택해 주세요.") ChatMode mode, String tool) {
}
