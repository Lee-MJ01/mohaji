package com.ssafy.bu0305.ai.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.ssafy.bu0305.ai.client.AiDailyBudget;

/** Spring AI ChatClient : 벤더 비종속 — 이 프로젝트의 코드는 ChatClient 인터페이스만 쓴다. 벤더 옵션은 여기서만 정한다 */
@Configuration
public class AiConfig {

    /**
     * 도구 입력을 정해진 모양으로만 쓰게 한다(strict). 끄면 AI 가 입력 뒤에 숫자나 빈칸을 끝없이 붙여 답이 60~90초 걸리거나 비는 일이 있다.
     * 설정 파일에는 이 항목이 없어 코드로 켠다.
     */
    @Bean
    ChatClient chatClient(ChatClient.Builder builder, AiDailyBudget budget) {
        return builder
                .defaultOptions(OpenAiChatOptions.builder().strict(true))
                .defaultAdvisors(new ModelBudgetAdvisor(budget))
                .build();
    }

    /** 일정 날짜 계산용 시계 (서울 시간) */
    @Bean
    Clock clock() {
        return Clock.system(ZoneId.of("Asia/Seoul"));
    }
}
