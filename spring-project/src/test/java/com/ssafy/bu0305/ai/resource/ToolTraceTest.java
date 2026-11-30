package com.ssafy.bu0305.ai.resource;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

class ToolTraceTest {

    @Test
    void callBeyondCap_returnsFallbackWithoutRunningBody() {
        ToolTrace trace = new ToolTrace(6);
        AtomicInteger bodyRuns = new AtomicInteger();
        for (int i = 1; i <= 6; i++) {
            String r = trace.record("t", null, () -> {
                bodyRuns.incrementAndGet();
                return "ok";
            }, x -> "s", e -> "fallback");
            assertThat(r).isEqualTo("ok");
        }
        String seventh = trace.record("t", null, () -> {
            bodyRuns.incrementAndGet();
            return "ok";
        }, x -> "s", e -> "fallback");
        assertThat(seventh).isEqualTo("fallback");
        assertThat(bodyRuns.get()).isEqualTo(6);
        assertThat(trace.records()).hasSize(7);
        assertThat(trace.last().success()).isFalse();
    }
}
