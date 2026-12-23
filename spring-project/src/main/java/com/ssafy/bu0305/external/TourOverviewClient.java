package com.ssafy.bu0305.external;

import java.time.Duration;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.HtmlUtils;

import com.ssafy.bu0305.config.EnjoyTripProperties;
import com.ssafy.bu0305.util.TtlCache;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;

/**
 * 한국관광공사 detailCommon2 로 장소 설명을 받는다 (우리 DB 에 설명이 없는 곳이 많다).
 * 키가 없거나 권한·통신 오류가 나면 TourIntroClient 처럼 조용히 넘어간다. 하루 호출 한도가 있어 받은 설명은 메모리에 둔다.
 */
@Slf4j
@Component
public class TourOverviewClient {

    private static final String URL = "https://apis.data.go.kr/B551011/KorService2/detailCommon2"
            + "?serviceKey={key}&MobileOS=ETC&MobileApp=EnjoyTrip&_type=json&contentId={id}";
    private static final int MAX_LENGTH = 300;
    private static final Duration TIMEOUT = Duration.ofMillis(2500);

    private final RestClient restClient;
    private final EnjoyTripProperties props;
    private final Duration timeout;
    /** 설명이 없는 곳은 "" 로 기억하고, 실패(null)는 기억하지 않는다. 500곳이면 약 0.3MB */
    private final TtlCache<Integer, String> cache = new TtlCache<>(Duration.ofDays(3), 500);
    private final ThreadPoolExecutor pool = newPool();

    @Autowired
    public TourOverviewClient(RestClient restClient, EnjoyTripProperties props) {
        this(restClient, props, TIMEOUT);
    }

    TourOverviewClient(RestClient restClient, EnjoyTripProperties props, Duration timeout) {
        this.restClient = restClient;
        this.props = props;
        this.timeout = timeout;
    }

    private static ThreadPoolExecutor newPool() {
        AtomicInteger n = new AtomicInteger();
        ThreadPoolExecutor pool = new ThreadPoolExecutor(8, 8, 30, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), r -> {
            Thread t = new Thread(r, "tour-overview-" + n.incrementAndGet());
            t.setDaemon(true);
            return t;
        });
        pool.allowCoreThreadTimeOut(true); // 쓰지 않을 때는 스레드를 남기지 않는다
        return pool;
    }

    @PreDestroy
    void shutdown() {
        pool.shutdownNow();
    }

    /** contentId 별 설명 (태그를 뺀 300자). 제한 시간 안에 못 받은 곳은 빠지고, 늦게 온 설명은 다음 질문에 쓴다 */
    public Map<Integer, String> fetchAll(Collection<Integer> contentIds) {
        String key = props.api().dataGoKrKey();
        if (contentIds.isEmpty() || key == null || key.isBlank()) {
            return Map.of();
        }
        Map<Integer, CompletableFuture<String>> jobs = new LinkedHashMap<>();
        contentIds.forEach(id -> jobs.computeIfAbsent(id, i -> CompletableFuture.supplyAsync(
                () -> cache.get(i, () -> load(key, i), v -> v != null), pool)));
        try {
            CompletableFuture.allOf(jobs.values().toArray(CompletableFuture[]::new))
                    .get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException e) {
            log.debug("관광공사 설명 일부 생략: {}", e.getClass().getSimpleName());
        }
        Map<Integer, String> found = new LinkedHashMap<>();
        jobs.forEach((id, job) -> {
            String overview = job.isDone() && !job.isCompletedExceptionally() ? job.join() : null;
            if (overview != null && !overview.isEmpty()) {
                found.put(id, overview);
            }
            job.cancel(false); // 아직 시작하지 않은 조회는 버린다
        });
        return found;
    }

    private String load(String key, int contentId) {
        try {
            Map<String, Object> item = TourIntroClient.extractItem(restClient.get().uri(URL, key, contentId).retrieve()
                    .body(new ParameterizedTypeReference<Map<String, Object>>() {
                    }));
            if (item == null) {
                return null;
            }
            Object overview = item.get("overview");
            return overview == null ? "" : clean(String.valueOf(overview));
        } catch (RuntimeException e) {
            log.debug("관광공사 detailCommon2 조회 생략 (contentId={}): {}", contentId, e.getClass().getSimpleName());
            return null;
        }
    }

    /** "첫 줄&lt;br&gt;둘째 줄" 같은 태그·특수문자를 풀고 300자로 줄인다 */
    public static String clean(String html) {
        String text = HtmlUtils.htmlUnescape(html).replaceAll("<[^>]{1,200}>", " ").replaceAll("\\s+", " ").trim();
        return text.length() > MAX_LENGTH ? text.substring(0, MAX_LENGTH) + "…" : text;
    }
}
