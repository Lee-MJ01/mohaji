package com.ssafy.bu0305.ai.itinerary;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.itinerary.CandidatePool.Candidate;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.Board;
import com.ssafy.bu0305.model.dto.BoardSearch;
import com.ssafy.bu0305.model.dto.DailyWeather;
import com.ssafy.bu0305.model.dto.Hotplace;
import com.ssafy.bu0305.model.dto.HotplaceSearch;
import com.ssafy.bu0305.model.dto.News;
import com.ssafy.bu0305.model.dto.WeatherResponse;
import com.ssafy.bu0305.model.mapper.AttractionMapper;
import com.ssafy.bu0305.model.mapper.BoardMapper;
import com.ssafy.bu0305.model.mapper.HotplaceMapper;
import com.ssafy.bu0305.model.mapper.NewsMapper;
import com.ssafy.bu0305.model.service.WeatherService;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;

/** 일정 ② 단계 : 후보 관광지·핫플·후기·날씨·최근 뉴스를 병렬로 모은다. 한 곳이 실패해도 나머지는 돌려준다. */
@Slf4j
@Component
public class CandidateCollector {

    /** 자료 하나를 기다리는 최대 시간 */
    static final Duration SOURCE_TIMEOUT = Duration.ofSeconds(8);
    static final int WEATHER_DAYS = 5;
    static final int NEWS_DAYS = 14;
    static final int NEWS_LIMIT = 10;
    static final int REVIEW_LIMIT = 5;
    static final int HOTPLACE_LIMIT = 10;
    // 관광지·문화시설 24 + 음식점 14 + 숙박 2 = 40
    private static final List<Integer> SIGHTS = List.of(12, 14);
    private static final List<Integer> FOOD = List.of(39);
    private static final List<Integer> STAY = List.of(32);

    private final AttractionMapper attractionMapper;
    private final HotplaceMapper hotplaceMapper;
    private final BoardMapper boardMapper;
    private final NewsMapper newsMapper;
    private final WeatherService weatherService;
    private final Clock clock;
    private final Executor executor;
    private final Duration timeout;
    private final ExecutorService ownedPool; // 직접 만든 풀일 때만 종료한다

    @Autowired
    public CandidateCollector(AttractionMapper attractionMapper, HotplaceMapper hotplaceMapper,
            BoardMapper boardMapper, NewsMapper newsMapper, WeatherService weatherService, Clock clock) {
        this(attractionMapper, hotplaceMapper, boardMapper, newsMapper, weatherService, clock, newPool(), SOURCE_TIMEOUT,
                true);
    }

    /** 테스트용 : 실행기를 직접 넣는다 (같은 스레드 실행기 등) */
    CandidateCollector(AttractionMapper attractionMapper, HotplaceMapper hotplaceMapper, BoardMapper boardMapper,
            NewsMapper newsMapper, WeatherService weatherService, Clock clock, Executor executor,
            Duration timeout) {
        this(attractionMapper, hotplaceMapper, boardMapper, newsMapper, weatherService, clock, executor, timeout,
                false);
    }

    private CandidateCollector(AttractionMapper attractionMapper, HotplaceMapper hotplaceMapper,
            BoardMapper boardMapper, NewsMapper newsMapper, WeatherService weatherService, Clock clock,
            Executor executor, Duration timeout, boolean owned) {
        this.attractionMapper = attractionMapper;
        this.hotplaceMapper = hotplaceMapper;
        this.boardMapper = boardMapper;
        this.newsMapper = newsMapper;
        this.weatherService = weatherService;
        this.clock = clock;
        this.executor = executor;
        this.timeout = timeout;
        this.ownedPool = owned ? (ExecutorService) executor : null;
    }

    private static ExecutorService newPool() {
        AtomicInteger n = new AtomicInteger();
        return Executors.newFixedThreadPool(5, r -> {
            Thread t = new Thread(r, "candidate-collector-" + n.incrementAndGet());
            t.setDaemon(true);
            return t;
        });
    }

    @PreDestroy
    void shutdown() {
        if (ownedPool != null) {
            ownedPool.shutdown();
        }
    }

    public CandidatePool collect(NormalizedRequest req, StepListener steps) {
        StepListener listener = steps != null ? steps : s -> {
        };
        RegionScope region = req.region();
        LocalDate today = LocalDate.now(clock);
        List<String> notes = new ArrayList<>();

        CompletableFuture<List<Candidate>> attractionsF = guarded(() -> findAttractions(region), List.of(),
                "여행지 후보를 가져오지 못했어요", "여행지 후보를 제때 가져오지 못했어요", notes);
        CompletableFuture<List<Hotplace>> hotplacesF = guarded(() -> findHotplaces(region), List.of(),
                "핫플레이스 정보를 가져오지 못했어요", "핫플레이스 정보를 제때 가져오지 못했어요", notes);
        CompletableFuture<List<Board>> reviewsF = guarded(() -> findReviews(region), List.of(),
                "여행 후기를 가져오지 못했어요", "여행 후기를 제때 가져오지 못했어요", notes);
        CompletableFuture<List<News>> newsF = guarded(() -> findNews(region, today), List.of(),
                "관련 뉴스를 가져오지 못했어요", "관련 뉴스를 제때 가져오지 못했어요", notes);
        CompletableFuture<Map<LocalDate, ItineraryDraft.Weather>> weatherF = attractionsF
                .thenCompose(list -> guarded(() -> findWeather(req, list, today), Map.of(),
                        "날씨 정보를 가져오지 못했어요", "날씨 정보를 제때 가져오지 못했어요", notes));

        List<Candidate> attractions = attractionsF.join();
        listener.step(region.name() + " 여행지 " + attractions.size() + "곳을 살펴봤어요");
        List<News> news = newsF.join();
        listener.step("관련 뉴스 " + news.size() + "건 확인 중");
        Map<LocalDate, ItineraryDraft.Weather> weather = weatherF.join();
        if (!weather.isEmpty()) {
            listener.step("날씨를 확인했어요");
        }
        List<Hotplace> hotplaces = hotplacesF.join();
        List<Board> reviews = reviewsF.join();

        return new CandidatePool(attractions, hotplaces, reviews, weather, news, List.copyOf(notes));
    }

    /** 실패하거나 시간이 지나면 빈 값 + 사용자용 메모. notes 는 여러 스레드가 쓰므로 동기화한다. */
    private <T> CompletableFuture<T> guarded(Supplier<T> source, T fallback, String note, String timeoutNote,
            List<String> notes) {
        return CompletableFuture.supplyAsync(source, executor).orTimeout(timeout.toMillis(), TimeUnit.MILLISECONDS)
                .exceptionally(e -> {
                    boolean timedOut = e instanceof TimeoutException || e.getCause() instanceof TimeoutException;
                    String text = timedOut ? timeoutNote : note;
                    log.warn("일정 자료 수집 실패: {} ({})", text, e.toString());
                    synchronized (notes) {
                        notes.add(text);
                    }
                    return fallback;
                });
    }

    private List<Candidate> findAttractions(RegionScope region) {
        List<Attraction> all = new ArrayList<>();
        all.addAll(attractionMapper.selectPopularCandidates(region.sidoCode(), region.gugunCode(), SIGHTS, 24));
        all.addAll(attractionMapper.selectPopularCandidates(region.sidoCode(), region.gugunCode(), FOOD, 14));
        all.addAll(attractionMapper.selectPopularCandidates(region.sidoCode(), region.gugunCode(), STAY, 2));
        return all.stream().filter(a -> a.getLatitude() != null && a.getLongitude() != null)
                .map(a -> new Candidate(a.getNo(), a.getTitle(),
                        a.getContentTypeId() == null ? 0 : a.getContentTypeId(), a.getLatitude(), a.getLongitude(),
                        a.getSiGunGuCode(), a.getAddr1(), a.getPopularity() == null ? 0 : a.getPopularity()))
                .limit(40).toList();
    }

    private List<Hotplace> findHotplaces(RegionScope region) {
        HotplaceSearch cond = new HotplaceSearch();
        cond.setSidoCode(region.sidoCode());
        cond.setSort("popular"); // 좋아요 순
        cond.setSize(HOTPLACE_LIMIT);
        return hotplaceMapper.selectList(cond);
    }

    private List<Board> findReviews(RegionScope region) {
        BoardSearch cond = new BoardSearch();
        cond.setKeyword(region.name());
        cond.setSort("views");
        cond.setSize(REVIEW_LIMIT);
        return boardMapper.selectList(cond);
    }

    private List<News> findNews(RegionScope region, LocalDate today) {
        return newsMapper.selectRecentBySido(region.sidoCode(), today.minusDays(NEWS_DAYS).atStartOfDay(),
                NEWS_LIMIT);
    }

    /** 여행일이 오늘부터 5일 이내인 날만. 지역 중심은 후보 좌표 평균. */
    private Map<LocalDate, ItineraryDraft.Weather> findWeather(NormalizedRequest req, List<Candidate> candidates,
            LocalDate today) {
        LocalDate last = today.plusDays(WEATHER_DAYS);
        LocalDate from = req.start().isBefore(today) ? today : req.start();
        LocalDate to = req.end().isAfter(last) ? last : req.end();
        if (candidates.isEmpty() || from.isAfter(to)) {
            return Map.of();
        }
        double lat = candidates.stream().mapToDouble(Candidate::lat).average().orElse(0);
        double lng = candidates.stream().mapToDouble(Candidate::lng).average().orElse(0);
        WeatherResponse res = weatherService.forecast(lat, lng);
        if (res == null || !res.available() || res.days() == null) {
            throw new IllegalStateException("weather unavailable");
        }
        Map<LocalDate, ItineraryDraft.Weather> out = new TreeMap<>();
        for (DailyWeather d : res.days()) {
            if (!d.date().isBefore(from) && !d.date().isAfter(to)) {
                out.put(d.date(), new ItineraryDraft.Weather(
                        d.description() + ", 최저 " + d.min() + "도 / 최고 " + d.max() + "도, 강수확률 " + d.pop() + "%",
                        d.icon()));
            }
        }
        return out;
    }
}
