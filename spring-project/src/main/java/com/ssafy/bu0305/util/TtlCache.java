package com.ssafy.bu0305.util;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/** 간단한 만료 캐시 (외부 API 응답 보관용). 스레드 안전, 최대 개수를 넘으면 전부 비운다 */
public class TtlCache<K, V> {

    private record Entry<V>(V value, long expireAt) {
    }

    private final Map<K, Entry<V>> map = new ConcurrentHashMap<>();
    private final long ttlMillis;
    private final int maxSize;
    private long nextPruneAt;

    public TtlCache(Duration ttl, int maxSize) {
        this.ttlMillis = ttl.toMillis();
        this.maxSize = maxSize;
    }

    public V get(K key, Supplier<V> loader) {
        return get(key, loader, v -> true);
    }

    /** keep 이 false 인 값(예: 일시적인 빈 응답)은 돌려주기만 하고 캐시하지 않는다 */
    public V get(K key, Supplier<V> loader, java.util.function.Predicate<V> keep) {
        long now = System.currentTimeMillis();
        Entry<V> e = map.get(key);
        if (e != null && e.expireAt() > now) {
            return e.value();
        }
        V v = loader.get(); // 실패하면 예외가 그대로 올라감 (캐시하지 않음)
        if (!keep.test(v)) {
            return v;
        }
        if (map.size() >= maxSize) {
            map.clear();
        }
        map.put(key, new Entry<>(v, now + ttlMillis));
        return v;
    }

    /** 처음 들어온 요청만 통과시킨다. 꽉 차면 이미 기억한 요청의 만료 시각을 지킨다. */
    public synchronized boolean putIfAbsent(K key, V value) {
        long now = System.currentTimeMillis();
        Entry<V> existing = map.get(key);
        if (existing != null && existing.expireAt() > now) {
            return false;
        }
        if (map.size() >= maxSize && now >= nextPruneAt) {
            map.entrySet().removeIf(entry -> entry.getValue().expireAt() <= now);
            nextPruneAt = now + Math.min(ttlMillis, 60_000);
        }
        if (existing == null && map.size() >= maxSize) {
            return false;
        }
        map.put(key, new Entry<>(value, now + ttlMillis));
        return true;
    }
}
