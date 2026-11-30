package com.ssafy.bu0305.ai.chat;

import java.time.LocalDateTime;

public record AiMessage(Long messageId, String conversationId, String role, String content,
        String draftId, LocalDateTime createdAt) {
}
