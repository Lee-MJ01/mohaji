package com.ssafy.bu0305.ai.itinerary;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.core.io.ByteArrayResource;

import com.ssafy.bu0305.ai.config.AiProperties;
import com.ssafy.bu0305.ai.prompt.Prompts;

/** 실제 AI 를 부르지 않는 테스트용 ChatModel 목 */
final class AiTestSupport {

    private AiTestSupport() {
    }

    static ChatModel modelReturning(String text) {
        ChatModel model = mock(ChatModel.class);
        when(model.getOptions()).thenReturn(ChatOptions.builder().build());
        when(model.call(any(Prompt.class)))
                .thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage(text)))));
        return model;
    }

    static ChatClient client(ChatModel model) {
        return ChatClient.create(model);
    }

    static Prompts prompts() {
        ByteArrayResource empty = new ByteArrayResource(new byte[0]);
        return new Prompts(empty, empty, empty, empty);
    }

    static AiProperties available() {
        return new AiProperties("test-key", "m", 500, 6, 10);
    }
}
