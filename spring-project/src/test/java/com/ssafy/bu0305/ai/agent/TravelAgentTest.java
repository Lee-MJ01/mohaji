package com.ssafy.bu0305.ai.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;

import com.ssafy.bu0305.ai.config.AiProperties;
import com.ssafy.bu0305.ai.prompt.Prompts;
import com.ssafy.bu0305.ai.tool.ToolRegistry;

class TravelAgentTest {

    @Test
    void reply_tellsTodayInKoreaToTheModel() {
        ChatClient client = mock(ChatClient.class, RETURNS_DEEP_STUBS);
        Prompts prompts = mock(Prompts.class);
        when(prompts.travelAgentSystem()).thenReturn("규칙");
        // 한국은 이미 12월 24일(목)이다
        Clock clock = Clock.fixed(Instant.parse("2026-12-23T16:00:00Z"), ZoneId.of("Asia/Seoul"));

        new TravelAgent(client, mock(ToolRegistry.class), prompts, mock(AiProperties.class), clock)
                .reply("c1", "이번 주말 강릉 날씨 어때", null, List.of(), null, text -> {
                });

        ArgumentCaptor<String> system = ArgumentCaptor.forClass(String.class);
        verify(client.prompt()).system(system.capture());
        assertThat(system.getValue()).startsWith("규칙").contains("오늘은 2026-12-24 (목)이다");
    }
}
