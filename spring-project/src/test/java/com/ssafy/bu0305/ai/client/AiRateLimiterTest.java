package com.ssafy.bu0305.ai.client;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.ssafy.bu0305.ai.config.AiProperties;
import com.ssafy.bu0305.config.RequestBudget;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Member;

class AiRateLimiterTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-23T03:00:00Z"), ZoneId.of("Asia/Seoul"));

    private static AiRateLimiter limiter(String apiKey, int guestLimit) {
        return new AiRateLimiter(new AiProperties(apiKey, "m", 500, 6, 10), new RequestBudget(CLOCK), guestLimit);
    }

    private static void use(AiRateLimiter limiter, Member login, String sessionId, int times) {
        for (int i = 0; i < times; i++) {
            assertDoesNotThrow(() -> limiter.checkGuest(login, sessionId));
        }
    }

    @Test
    void guest_blockedAfterLimit_withLoginGuide() {
        AiRateLimiter limiter = limiter("key", 3);
        use(limiter, null, "s1", 3);

        ApiException e = assertThrows(ApiException.class, () -> limiter.checkGuest(null, "s1"));

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, e.getStatus());
        assertTrue(e.getMessage().contains("3번") && e.getMessage().contains("로그인"));
    }

    @Test
    void guest_sessionsAreCountedSeparately() {
        AiRateLimiter limiter = limiter("key", 1);
        use(limiter, null, "s1", 1);
        use(limiter, null, "s2", 1);
        assertThrows(ApiException.class, () -> limiter.checkGuest(null, "s1"));
    }

    @Test
    void member_isNotLimited_evenInSessionUsedUpAsGuest() {
        AiRateLimiter limiter = limiter("key", 1);
        use(limiter, null, "s1", 1);
        use(limiter, new Member(), "s1", 20);
    }

    @Test
    void zeroLimitOrMissingKey_isNotLimited() {
        use(limiter("key", 0), null, "s1", 20);
        use(limiter("", 1), null, "s1", 20);
    }
}
