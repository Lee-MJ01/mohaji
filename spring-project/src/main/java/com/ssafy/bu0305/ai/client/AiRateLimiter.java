package com.ssafy.bu0305.ai.client;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.config.AiProperties;
import com.ssafy.bu0305.exception.ApiException;

import lombok.RequiredArgsConstructor;

/** 세션별 분당 요청 제한 (LLM 비용·남용 방지). 한도를 넘으면 429 */
@Component
@RequiredArgsConstructor
public class AiRateLimiter {

    private static final long WINDOW_MS = 60_000;

    private final AiProperties props;
    private final ConcurrentHashMap<String, Deque<Long>> hits = new ConcurrentHashMap<>();

    public void check(String sessionId) {
        int limit = props.rateLimitPerMinute();
        if (limit <= 0) {
            return;
        }
        long now = System.currentTimeMillis();
        Deque<Long> deque = hits.computeIfAbsent(sessionId, k -> new ArrayDeque<>());
        synchronized (deque) {
            while (!deque.isEmpty() && now - deque.peekFirst() > WINDOW_MS) {
                deque.pollFirst();
            }
            if (deque.size() >= limit) {
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "잠시 후 다시 시도해 주세요.");
            }
            deque.addLast(now);
        }
    }
}
