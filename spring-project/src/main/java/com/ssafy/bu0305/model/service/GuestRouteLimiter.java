package com.ssafy.bu0305.model.service;

import java.time.Clock;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.exception.ApiException;

/** 비회원 길찾기 비용을 세션의 요청 수와 IP의 구간 수로 제한한다. */
@Component
public class GuestRouteLimiter {
    private static final long MINUTE_MS = 60_000;
    private static final long HOUR_MS = 60 * MINUTE_MS;
    private static final int MAX_REQUESTS = 6;
    private static final int MAX_LEGS = 300;
    private static final int MAX_KEYS = 10_000;

    private final Clock clock;
    private final ConcurrentHashMap<String, Window> sessions = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Window> ips = new ConcurrentHashMap<>();
    private long nextCleanup;

    public GuestRouteLimiter() {
        this(Clock.systemUTC());
    }

    GuestRouteLimiter(Clock clock) {
        this.clock = clock;
    }

    /** 두 한도를 함께 검사하고 허용된 요청만 차감한다. */
    public synchronized void check(String sessionId, String ip, int legCount) {
        long now = clock.millis();
        if (now >= nextCleanup) {
            sessions.values().removeIf(window -> window.inactiveSince(now - MINUTE_MS));
            ips.values().removeIf(window -> window.inactiveSince(now - HOUR_MS));
            nextCleanup = now + MINUTE_MS;
        }

        Window session = sessions.get(sessionId);
        Window address = ips.get(ip);
        if ((session != null && session.countSince(now - MINUTE_MS) >= MAX_REQUESTS)
                || (address == null ? 0 : address.countSince(now - HOUR_MS)) + legCount > MAX_LEGS) {
            throw limitReached();
        }

        int newKeys = (session == null ? 1 : 0) + (address == null && legCount > 0 ? 1 : 0);
        if (sessions.size() + ips.size() + newKeys > MAX_KEYS) {
            throw limitReached();
        }
        sessions.computeIfAbsent(sessionId, key -> new Window()).add(now, 1);
        if (legCount > 0) {
            ips.computeIfAbsent(ip, key -> new Window()).add(now, legCount);
        }
    }

    private static ApiException limitReached() {
        return new ApiException(HttpStatus.TOO_MANY_REQUESTS, "잠시 후 다시 시도해 주세요.");
    }

    private record Hit(long time, int count) {
    }

    private static final class Window {
        private final Deque<Hit> hits = new ArrayDeque<>();
        private int count;

        int countSince(long cutoff) {
            while (!hits.isEmpty() && hits.peekFirst().time() <= cutoff) {
                count -= hits.removeFirst().count();
            }
            return count;
        }

        boolean inactiveSince(long cutoff) {
            return hits.isEmpty() || hits.peekLast().time() <= cutoff;
        }

        void add(long time, int amount) {
            hits.addLast(new Hit(time, amount));
            count += amount;
        }
    }
}
