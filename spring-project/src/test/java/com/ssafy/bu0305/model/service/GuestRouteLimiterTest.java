package com.ssafy.bu0305.model.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.ssafy.bu0305.exception.ApiException;

class GuestRouteLimiterTest {
    private final Clock clock = mock(Clock.class);
    private final GuestRouteLimiter limiter = new GuestRouteLimiter(clock);

    @Test
    void rejectsSeventhRequestAndReopensAfterOneMinute() {
        for (int i = 0; i < 6; i++) {
            limiter.check("guest", "ip", 1);
        }
        assertLimited("guest", "ip", 1);
        when(clock.millis()).thenReturn(59_999L);
        assertLimited("guest", "ip", 1);
        when(clock.millis()).thenReturn(60_000L);
        limiter.check("guest", "ip", 1);
    }

    @Test
    void countsLegsAcrossSessionsOnTheSameIp() {
        for (int i = 0; i < 7; i++) {
            limiter.check("guest" + i, "ip", 40);
        }
        assertLimited("new", "ip", 21);
        limiter.check("new", "ip", 20);
        assertLimited("another", "ip", 1);
        limiter.check("another", "other-ip", 1);
        when(clock.millis()).thenReturn(3_600_000L);
        limiter.check("new", "ip", 40);
    }

    @Test
    void capsTrackedKeysAndReclaimsExpiredSessions() {
        for (int i = 0; i < 9_999; i++) {
            limiter.check("guest" + i, "ip", 0);
        }
        limiter.check("guest0", "ip", 1);
        assertLimited("new", "ip", 1);
        when(clock.millis()).thenReturn(60_000L);
        limiter.check("new", "ip", 1);
    }

    private void assertLimited(String session, String ip, int legs) {
        assertThat(assertThrows(ApiException.class, () -> limiter.check(session, ip, legs)).getStatus())
                .isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
    }
}
