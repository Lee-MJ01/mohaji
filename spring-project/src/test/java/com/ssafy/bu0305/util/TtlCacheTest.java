package com.ssafy.bu0305.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

class TtlCacheTest {

    @Test
    void 만료_전에는_같은_값을_돌려주고_loader는_한_번만_호출된다() {
        TtlCache<String, Integer> cache = new TtlCache<>(Duration.ofSeconds(10), 10);
        AtomicInteger calls = new AtomicInteger();

        int first = cache.get("k", calls::incrementAndGet);
        int second = cache.get("k", calls::incrementAndGet);

        assertEquals(1, first);
        assertEquals(1, second);
        assertEquals(1, calls.get());
    }

    @Test
    void 만료_후에는_loader를_다시_호출한다() throws InterruptedException {
        TtlCache<String, Integer> cache = new TtlCache<>(Duration.ofMillis(30), 10);
        AtomicInteger calls = new AtomicInteger();

        cache.get("k", calls::incrementAndGet);
        Thread.sleep(80);
        int again = cache.get("k", calls::incrementAndGet);

        assertEquals(2, again);
        assertEquals(2, calls.get());
    }

    @Test
    void loader가_예외를_던지면_캐시하지_않는다() {
        TtlCache<String, Integer> cache = new TtlCache<>(Duration.ofSeconds(10), 10);

        assertThrows(IllegalStateException.class, () -> cache.get("k", () -> {
            throw new IllegalStateException("외부 API 실패");
        }));
        assertEquals(7, cache.get("k", () -> 7));
    }

    @Test
    void keep이_거짓인_값은_캐시하지_않는다() {
        TtlCache<String, String> cache = new TtlCache<>(Duration.ofMinutes(10), 10);
        AtomicInteger calls = new AtomicInteger();

        assertEquals("", cache.get("k", () -> calls.incrementAndGet() == 1 ? "" : "v", s -> !s.isEmpty()));
        assertEquals("v", cache.get("k", () -> calls.incrementAndGet() == 1 ? "" : "v", s -> !s.isEmpty()));
        assertEquals("v", cache.get("k", () -> "x", s -> !s.isEmpty())); // 이번엔 캐시된 값
        assertEquals(2, calls.get());
    }

    @Test
    void 최대_개수를_넘으면_비운다() {
        TtlCache<Integer, Integer> cache = new TtlCache<>(Duration.ofSeconds(10), 2);
        AtomicInteger calls = new AtomicInteger();

        cache.get(1, calls::incrementAndGet);
        cache.get(2, calls::incrementAndGet);
        cache.get(3, calls::incrementAndGet); // 가득 차서 전부 비움
        cache.get(1, calls::incrementAndGet); // 다시 로드

        assertEquals(4, calls.get());
    }
}
