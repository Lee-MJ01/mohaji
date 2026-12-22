package com.ssafy.bu0305.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Member;

class LoginAttemptLimiterTest {

    private final Clock clock = mock(Clock.class);
    private final Instant now = Instant.parse("2026-12-22T03:00:00Z");
    private final LoginAttemptLimiter limiter = new LoginAttemptLimiter(clock, 100);

    @Test
    void 계정과_IP_조합은_5회_실패_후_10분간_잠긴다() {
        when(clock.instant()).thenReturn(now);
        for (int i = 0; i < 5; i++) {
            limiter.authenticate("ip1", " Traveler ", () -> null);
        }
        assertLimited("ip1", "traveler");
        assertThat(limiter.authenticate("ip2", "traveler", Member::new)).isNotNull();

        when(clock.instant()).thenReturn(now.plusSeconds(599));
        assertLimited("ip1", "traveler");
        when(clock.instant()).thenReturn(now.plusSeconds(600));
        assertThat(limiter.authenticate("ip1", "traveler", Member::new)).isNotNull();
    }

    @Test
    void 성공은_계정_IP_기록만_지우고_IP_전체_실패_30회는_유지한다() {
        when(clock.instant()).thenReturn(now);
        for (int i = 0; i < 4; i++) {
            limiter.authenticate("ip", "id", () -> null);
        }
        assertThat(limiter.authenticate("ip", "id", Member::new)).isNotNull();
        for (int i = 0; i < 4; i++) {
            limiter.authenticate("ip", "id", () -> null);
        }
        for (int i = 8; i < 30; i++) {
            limiter.authenticate("ip", "id" + i, () -> null);
        }
        assertLimited("ip", "different");
    }

    private void assertLimited(String ip, String id) {
        var error = assertThrows(ApiException.class, () -> limiter.authenticate(ip, id, () -> {
            throw new AssertionError("잠긴 요청에서 비밀번호를 확인했어요.");
        }));
        assertThat(error.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
    }
}
