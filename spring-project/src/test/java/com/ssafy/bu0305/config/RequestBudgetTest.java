package com.ssafy.bu0305.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.config.RequestBudget.Quota;

class RequestBudgetTest {

    @Test
    void 한도를_넘긴_요청은_다른_카운터를_차감하지_않고_날짜가_바뀌면_초기화한다() {
        Clock clock = mock(Clock.class);
        Instant noon = Instant.parse("2026-12-22T03:00:00Z");
        when(clock.instant()).thenReturn(noon);
        when(clock.getZone()).thenReturn(ZoneId.of("Asia/Seoul"));
        var budget = new RequestBudget(clock, 3);
        var minute = Quota.minute("ip", "a", 1);
        var day = Quota.day("ip", "a", 2);

        assertThat(budget.tryAcquire(minute, day)).isTrue();
        assertThat(budget.tryAcquire(minute, day)).isFalse();
        when(clock.instant()).thenReturn(noon.plusSeconds(60));
        assertThat(budget.tryAcquire(minute, day)).isTrue();
        when(clock.instant()).thenReturn(noon.plusSeconds(120));
        assertThat(budget.tryAcquire(minute, day)).isFalse();
        when(clock.instant()).thenReturn(Instant.parse("2026-12-22T15:00:00Z"));
        assertThat(budget.tryAcquire(minute, day)).isTrue();
    }

    @Test
    void 키_정원이_차면_새_키를_거절하고_오래된_키는_정리한다() {
        Clock clock = mock(Clock.class);
        Instant now = Instant.parse("2026-12-22T03:00:00Z");
        when(clock.instant()).thenReturn(now);
        var budget = new RequestBudget(clock, 1);

        assertThat(budget.tryAcquire(Quota.minute("ip", "a", 3))).isTrue();
        assertThat(budget.tryAcquire(Quota.minute("ip", "b", 3))).isFalse();
        assertThat(budget.tryAcquire(Quota.minute("ip", "a", 3))).isTrue();
        when(clock.instant()).thenReturn(now.plusSeconds(60));
        assertThat(budget.tryAcquire(Quota.minute("ip", "b", 3))).isTrue();
    }
}
