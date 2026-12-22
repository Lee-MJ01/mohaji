package com.ssafy.bu0305.ai.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;

import com.ssafy.bu0305.ai.client.AiDailyBudget;
import com.ssafy.bu0305.config.RequestBudget;

class ModelBudgetAdvisorTest {

    @Test
    void 공통_한도를_다_쓰면_다음_모델_호출은_실행하지_않는다() {
        ChatModel model = mock(ChatModel.class);
        when(model.getOptions()).thenReturn(ChatOptions.builder().build());
        when(model.call(any(Prompt.class))).thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage("ok")))));
        Clock clock = Clock.fixed(Instant.parse("2026-12-22T03:00:00Z"), ZoneId.of("Asia/Seoul"));
        var budget = new AiDailyBudget(new RequestBudget(clock), clock, 2);
        ChatClient client = ChatClient.builder(model).defaultAdvisors(new ModelBudgetAdvisor(budget)).build();

        var day = budget.reserve();
        budget.withReservation(day, () -> assertThat(client.prompt().user("stream turn").call().content()).isEqualTo("ok"));
        assertThat(client.prompt().user("batch summary").call().content()).isEqualTo("ok");
        assertThrows(AiDailyBudget.Exhausted.class, () -> client.prompt().user("over budget").call().content());
        verify(model, times(2)).call(any(Prompt.class));
    }
}
