package com.ssafy.bu0305.ai.config;

import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.core.Ordered;

import com.ssafy.bu0305.ai.client.AiDailyBudget;

import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;

/** 도구 루프의 각 모델 호출과 배치 요약에도 공통 한도를 적용한다. */
@Slf4j
public record ModelBudgetAdvisor(AiDailyBudget budget) implements CallAdvisor, StreamAdvisor {

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        budget.acquire();
        long start = System.nanoTime();
        try {
            return chain.nextCall(request);
        } finally {
            log.debug("AI 호출 {}ms", (System.nanoTime() - start) / 1_000_000);
        }
    }

    @Override
    public Flux<ChatClientResponse> adviseStream(ChatClientRequest request, StreamAdvisorChain chain) {
        return Flux.defer(() -> {
            budget.acquire();
            return chain.nextStream(request);
        });
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE - 100;
    }

    @Override
    public String getName() {
        return "ModelBudgetAdvisor";
    }
}
