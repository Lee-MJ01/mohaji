package com.ssafy.bu0305.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 대화 스트림 요청. conversationId 가 없으면 새 대화(로그인) 또는 세션 대화(비로그인) */
public record ChatStreamRequest(String conversationId,
        @NotBlank(message = "질문을 입력해 주세요.") @Size(max = 500, message = "질문은 500자 이하로 입력해 주세요.") String message,
        String roomId,
        String greeting) {

    public ChatStreamRequest(String conversationId, String message) {
        this(conversationId, message, null, null);
    }
}
