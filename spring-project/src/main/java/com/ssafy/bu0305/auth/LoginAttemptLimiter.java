package com.ssafy.bu0305.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Member;

/** 로그인 검증 중인 요청도 함께 세어 실패 기록 전 동시 요청으로 제한을 넘지 않게 한다. */
@Component
public class LoginAttemptLimiter {

    private static final Duration WINDOW = Duration.ofMinutes(10);
    private static final String MESSAGE = "로그인 시도가 많아요. 10분 뒤에 다시 시도해 주세요.";

    private final Clock clock;
    private final int maxKeys;
    private final Map<Key, Attempts> attempts = new HashMap<>();
    private Instant nextCleanup = Instant.MIN;

    @Autowired
    public LoginAttemptLimiter(Clock clock) {
        this(clock, 50_000);
    }

    public LoginAttemptLimiter(Clock clock, int maxKeys) {
        this.clock = clock;
        this.maxKeys = maxKeys;
    }

    public Member authenticate(String ip, String userId, Supplier<Member> action) {
        String id = userId == null ? "" : userId.trim().toLowerCase(Locale.ROOT);
        Key ipKey = new Key(ip, null);
        Key pairKey = new Key(ip, id.length() <= 20 ? id : "");
        reserve(ipKey, pairKey);

        Member member = null;
        boolean completed = false;
        try {
            member = action.get();
            completed = true;
            return member;
        } finally {
            complete(ipKey, pairKey, completed, member != null);
        }
    }

    private synchronized void reserve(Key ip, Key pair) {
        Instant now = clock.instant();
        if (!now.isBefore(nextCleanup)) {
            attempts.values().removeIf(entry -> {
                entry.expire(now);
                return entry.idle();
            });
            nextCleanup = now.plusSeconds(30);
        }
        int newKeys = (attempts.containsKey(ip) ? 0 : 1) + (attempts.containsKey(pair) ? 0 : 1);
        if (newKeys > maxKeys - attempts.size() || blocked(ip, 30, now) || blocked(pair, 5, now)) {
            throw ApiException.tooManyRequests(MESSAGE);
        }
        attempts.computeIfAbsent(ip, ignored -> new Attempts()).inFlight++;
        attempts.computeIfAbsent(pair, ignored -> new Attempts()).inFlight++;
    }

    private boolean blocked(Key key, int limit, Instant now) {
        Attempts entry = attempts.get(key);
        if (entry == null) {
            return false;
        }
        entry.expire(now);
        return now.isBefore(entry.lockedUntil) || entry.failures.size() + entry.inFlight >= limit;
    }

    private synchronized void complete(Key ip, Key pair, boolean completed, boolean success) {
        Instant now = clock.instant();
        finish(ip, 30, completed && !success, false, now);
        finish(pair, 5, completed && !success, success, now);
    }

    private void finish(Key key, int limit, boolean failed, boolean reset, Instant now) {
        Attempts entry = attempts.get(key);
        entry.inFlight--;
        entry.expire(now);
        if (reset) {
            entry.failures.clear();
            entry.lockedUntil = Instant.MIN;
        } else if (failed) {
            entry.failures.addLast(now);
            if (entry.failures.size() >= limit) {
                entry.lockedUntil = now.plus(WINDOW);
            }
        }
        if (entry.idle()) {
            attempts.remove(key);
        }
    }

    private record Key(String ip, String userId) {
    }

    private static final class Attempts {
        private final ArrayDeque<Instant> failures = new ArrayDeque<>();
        private Instant lockedUntil = Instant.MIN;
        private int inFlight;

        private void expire(Instant now) {
            Instant cutoff = now.minus(WINDOW);
            while (!failures.isEmpty() && !failures.peekFirst().isAfter(cutoff)) {
                failures.removeFirst();
            }
            if (!now.isBefore(lockedUntil)) {
                lockedUntil = Instant.MIN;
            }
        }

        private boolean idle() {
            return inFlight == 0 && failures.isEmpty() && lockedUntil.equals(Instant.MIN);
        }
    }
}
