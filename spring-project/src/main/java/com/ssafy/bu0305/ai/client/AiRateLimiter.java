package com.ssafy.bu0305.ai.client;

import java.time.Clock;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.config.AiProperties;
import com.ssafy.bu0305.config.RequestBudget;
import com.ssafy.bu0305.config.RequestBudget.Quota;
import com.ssafy.bu0305.exception.ApiException;

/** 대화·추천·배치가 쓰는 분당 한도와 HTTP AI 요청의 IP 한도. */
@Component
public class AiRateLimiter {

    private final AiProperties props;
    private final RequestBudget budget;

    @Autowired
    public AiRateLimiter(AiProperties props, RequestBudget budget) {
        this.props = props;
        this.budget = budget;
    }

    public AiRateLimiter(AiProperties props) {
        this(props, new RequestBudget(Clock.systemUTC()));
    }

    public void check(String sessionId) {
        int limit = props.rateLimitPerMinute();
        if (limit > 0 && !budget.tryAcquire(Quota.minute("ai-session", sessionId, limit))) {
            throw ApiException.tooManyRequests("잠시 후 다시 시도해 주세요.");
        }
    }

    public void checkIp(String ip) {
        if (!budget.tryAcquire(Quota.minute("ai-ip", ip, 20), Quota.day("ai-ip", ip, 100))) {
            throw ApiException.tooManyRequests("잠시 후 다시 시도해 주세요.");
        }
    }
}
