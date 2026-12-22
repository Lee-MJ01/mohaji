package com.ssafy.bu0305.ai.client;

import java.time.Clock;
import java.time.LocalDate;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.config.RequestBudget;
import com.ssafy.bu0305.config.RequestBudget.Quota;
import com.ssafy.bu0305.exception.ApiException;
import org.springframework.http.HttpStatus;

/** 각 모델 호출 직전에 전체 일일 한도를 차감한다. */
@Component
public class AiDailyBudget {

    public static final String MESSAGE = "오늘의 AI 사용량을 모두 썼어요. 내일 다시 시도해 주세요.";

    private final RequestBudget budget;
    private final Quota quota;
    private final Clock clock;
    private final ThreadLocal<LocalDate> reservedCall = new ThreadLocal<>();

    public AiDailyBudget(RequestBudget budget, Clock clock, @Value("${enjoytrip.ai.daily-limit:500}") int limit) {
        this.budget = budget;
        this.clock = clock;
        this.quota = Quota.day("ai-global", "", limit);
    }

    /** SSE 의 첫 호출에 한해 HTTP 응답을 시작하기 전에 한도를 확보한다. */
    public LocalDate reserve() {
        LocalDate day = LocalDate.now(clock);
        if (!budget.tryAcquire(quota)) {
            throw new Exhausted();
        }
        return day;
    }

    public void withReservation(LocalDate day, Runnable task) {
        reservedCall.set(day);
        try {
            task.run();
        } finally {
            reservedCall.remove();
        }
    }

    public void acquire() {
        LocalDate reservation = reservedCall.get();
        reservedCall.remove();
        if (!LocalDate.now(clock).equals(reservation)) {
            reserve();
        }
    }

    public static class Exhausted extends ApiException {
        public Exhausted() {
            super(HttpStatus.TOO_MANY_REQUESTS, MESSAGE);
        }
    }
}
