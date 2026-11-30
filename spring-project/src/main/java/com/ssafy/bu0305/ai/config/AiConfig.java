package com.ssafy.bu0305.ai.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Spring AI ChatClient : 벤더 비종속 — 이 프로젝트의 코드는 ChatClient 인터페이스만 쓴다 */
@Configuration
public class AiConfig {

    @Bean
    ChatClient chatClient(ChatClient.Builder builder) {
        return builder
                .defaultAdvisors(SimpleLoggerAdvisor.builder().build())
                .build();
    }

    /** 일정 날짜 계산용 시계 (서울 시간) */
    @Bean
    Clock clock() {
        return Clock.system(ZoneId.of("Asia/Seoul"));
    }
}
