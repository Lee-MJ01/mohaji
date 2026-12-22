package com.ssafy.bu0305.config;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** 한 서버에서 시간 창별 요청을 계산한다. 정원이 차면 새 키를 거부한다. */
@Component
public class RequestBudget {

    private final Clock clock;
    private final int maxKeys;
    private final Map<Key, ArrayDeque<Instant>> hits = new HashMap<>();
    private Instant nextCleanup = Instant.MIN;

    @Autowired
    public RequestBudget(Clock clock) {
        this(clock, 50_000);
    }

    public RequestBudget(Clock clock, int maxKeys) {
        this.clock = clock;
        this.maxKeys = maxKeys;
    }

    public record Quota(String scope, String subject, Duration window, int limit) {
        public static Quota minute(String scope, String subject, int limit) {
            return new Quota(scope, subject, Duration.ofMinutes(1), limit);
        }

        public static Quota day(String scope, String subject, int limit) {
            return new Quota(scope, subject, null, limit);
        }

        private Key key() {
            return new Key(scope, subject, window);
        }
    }

    public synchronized boolean tryAcquire(Quota... quotas) {
        Instant now = clock.instant();
        if (!now.isBefore(nextCleanup)) {
            hits.entrySet().removeIf(entry -> {
                expire(entry.getValue(), cutoff(now, entry.getKey().window()));
                return entry.getValue().isEmpty();
            });
            nextCleanup = now.plusSeconds(30);
        }
        Set<Key> keys = new HashSet<>();
        int newKeys = 0;
        for (Quota quota : quotas) {
            Key key = quota.key();
            if (!keys.add(key)) {
                throw new IllegalArgumentException("같은 요청 한도가 중복됐어요.");
            }
            ArrayDeque<Instant> history = hits.get(key);
            if (history == null) {
                newKeys++;
                if (quota.limit() <= 0) {
                    return false;
                }
            } else {
                expire(history, cutoff(now, key.window()));
                if (history.size() >= quota.limit()) {
                    return false;
                }
            }
        }
        if (newKeys > maxKeys - hits.size()) {
            return false;
        }
        for (Key key : keys) {
            hits.computeIfAbsent(key, ignored -> new ArrayDeque<>()).addLast(now);
        }
        return true;
    }

    private Instant cutoff(Instant now, Duration window) {
        if (window != null) {
            return now.minus(window);
        }
        return LocalDate.ofInstant(now, clock.getZone()).atStartOfDay(clock.getZone()).toInstant().minusNanos(1);
    }

    private static void expire(ArrayDeque<Instant> history, Instant cutoff) {
        while (!history.isEmpty() && !history.peekFirst().isAfter(cutoff)) {
            history.removeFirst();
        }
    }

    private record Key(String scope, String subject, Duration window) {
    }
}
