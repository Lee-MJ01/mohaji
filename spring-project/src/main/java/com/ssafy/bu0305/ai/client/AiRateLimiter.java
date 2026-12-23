package com.ssafy.bu0305.ai.client;

import java.time.Clock;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.config.AiProperties;
import com.ssafy.bu0305.config.RequestBudget;
import com.ssafy.bu0305.config.RequestBudget.Quota;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Member;

/** 대화·추천·배치가 쓰는 분당 한도, HTTP AI 요청의 IP 한도, 비로그인 세션의 하루 한도. */
@Component
public class AiRateLimiter {

    private final AiProperties props;
    private final RequestBudget budget;
    private final int guestSessionLimit;

    @Autowired
    public AiRateLimiter(AiProperties props, RequestBudget budget,
            @Value("${enjoytrip.ai.guest-session-limit:10}") int guestSessionLimit) {
        this.props = props;
        this.budget = budget;
        this.guestSessionLimit = guestSessionLimit;
    }

    public AiRateLimiter(AiProperties props) {
        this(props, new RequestBudget(Clock.systemUTC()), 0);
    }

    public void check(String sessionId) {
        int limit = props.rateLimitPerMinute();
        if (limit > 0 && !budget.tryAcquire(Quota.minute("ai-session", sessionId, limit))) {
            throw ApiException.tooManyRequests("잠시 후 다시 시도해 주세요.");
        }
    }

    /** 비로그인은 세션마다 하루 정해진 횟수만 AI 를 쓴다. AI 키가 없으면 비용이 없어 세지 않고, 0 이하면 제한하지 않는다. */
    public void checkGuest(Member login, String sessionId) {
        if (login != null || guestSessionLimit <= 0 || !props.available()) {
            return;
        }
        if (!budget.tryAcquire(Quota.day("ai-guest", sessionId, guestSessionLimit))) {
            throw ApiException.tooManyRequests("로그인하지 않으면 AI에게 " + guestSessionLimit
                    + "번까지 물어볼 수 있어요. 로그인하면 이어서 쓸 수 있어요.");
        }
    }

    public void checkIp(String ip) {
        if (!budget.tryAcquire(Quota.minute("ai-ip", ip, 20), Quota.day("ai-ip", ip, 100))) {
            throw ApiException.tooManyRequests("잠시 후 다시 시도해 주세요.");
        }
    }
}
