package com.ssafy.bu0305.ai.chat;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonIgnore;

public record AiConversation(String conversationId, String userId, String title,
        LocalDateTime createdAt, LocalDateTime updatedAt, @JsonIgnore String roomId) {

    public AiConversation(String conversationId, String userId, String title, LocalDateTime createdAt,
            LocalDateTime updatedAt) {
        this(conversationId, userId, title, createdAt, updatedAt, null);
    }
}
