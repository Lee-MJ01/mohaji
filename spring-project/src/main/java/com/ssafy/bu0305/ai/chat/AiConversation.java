package com.ssafy.bu0305.ai.chat;

import java.time.LocalDateTime;

public record AiConversation(String conversationId, String userId, String title,
        LocalDateTime createdAt, LocalDateTime updatedAt) {
}
