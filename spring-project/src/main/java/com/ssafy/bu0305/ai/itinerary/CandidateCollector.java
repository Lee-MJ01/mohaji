package com.ssafy.bu0305.ai.itinerary;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiFunction;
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
    // 기본 후보 : 유형별로 300곳씩 받아 Java 에서 고른다
    static final int POOL_PER_TYPE = 300;
    static final int SIGHT_COUNT = 24;
    static final int FOOD_COUNT = 14;
    static final int STAY_COUNT = 2;
    // 먹거리 여행 : 관광지 12 + 음식점 20 + 카페 6
    static final int FOODIE_SIGHT_COUNT = 12;
    static final int FOODIE_FOOD_COUNT = 20;
    static final int FOODIE_CAFE_COUNT = 6;
    // 요청 장소 + 기존 초안 장소 + 기본 후보 전체 상한
    static final int MAX_CANDIDATES = 60;
    static final int LONG_SIGHT_COUNT = 45;
    static final int LONG_FOOD_COUNT = 26;
    static final int LONG_MAX_CANDIDATES = 85;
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

    /** baseNos : 고치는 중인 기존 초안의 장소 번호 (후보에서 빠지면 검증 단계가 지우므로 꼭 후보에 넣는다) */
    public CandidatePool collect(NormalizedRequest req, List<Integer> baseNos, StepListener steps) {
        StepListener listener = steps != null ? steps : s -> {
        };
        RegionScope region = req.region();
        LocalDate today = LocalDate.now(clock);
        List<String> notes = new ArrayList<>();
        List<Integer> base = baseNos == null ? List.of() : baseNos;

        CompletableFuture<List<Candidate>> attractionsF = guarded(() -> findAttractions(req, base, notes), List.of(),
                "여행지 후보를 가져오지 못했어요", "여행지 후보를 제때 가져오지 못했어요", notes);
        CompletableFuture<List<Hotplace>> hotplacesF = guarded(() -> findHotplaces(region), List.of(),
                "핫플레이스 정보를 가져오지 못했어요", "핫플레이스 정보를 제때 가져오지 못했어요", notes);
        CompletableFuture<List<Board>> reviewsF = guarded(() -> findReviews(region), List.of(),
                "여행 후기를 가져오지 못했어요", "여행 후기를 제때 가져오지 못했어요", notes);
        CompletableFuture<List<News>> newsF = guarded(() -> findNews(region, today), List.of(),
                "관련 뉴스를 가져오지 못했어요", "관련 뉴스를 제때 가져오지 못했어요", notes);
        CompletableFuture<Map<LocalDate, ItineraryDraft.Weather>> weatherF = req.undated()
                ? CompletableFuture.completedFuture(Map.of()) : attractionsF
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
                    log.warn("일정 자료 수집 실패: {} ({})", text, e.getClass().getSimpleName());
                    synchronized (notes) {
                        notes.add(text);
                    }
                    return fallback;
                });
    }

    /** 순서 : 요청 장소 → 기존 초안 장소 → 고르게 뽑은 기본 후보. 번호 중복은 빼고 전체 최대 60 */
    private List<Candidate> findAttractions(NormalizedRequest req, List<Integer> baseNos, List<String> notes) {
        RegionScope region = req.region();
        List<Candidate> picked = new ArrayList<>(findRequestedPlaces(req, notes));
        for (Integer no : baseNos) {
            Attraction a = no == null ? null : attractionMapper.selectByNo(no);
            if (a != null && hasPosition(a)) {
                picked.add(toCandidate(a));
            }
        }
        long seed = Objects.hash(region.sidoCode(), region.gugunCode(), req.start());
        ItineraryTheme theme = ItineraryTheme.from(req.style());
        // 먹거리 여행이면 볼거리를 줄이고 음식점·카페를 늘린다
        boolean foodie = ItineraryTheme.foodie(req.style());
        int nights = req.start() != null && req.end() != null
                ? (int) Math.max(0, java.time.temporal.ChronoUnit.DAYS.between(req.start(), req.end())) : 0;
        // 나흘이 넘는 여행은 기본 후보로는 뒤쪽 날이 비어서 일수에 맞춰 늘린다
        int sightCount = foodie ? FOODIE_SIGHT_COUNT : Math.max(SIGHT_COUNT, Math.min(LONG_SIGHT_COUNT, (nights + 1) * 7));
        int foodCount = foodie ? FOODIE_FOOD_COUNT : Math.max(FOOD_COUNT, Math.min(LONG_FOOD_COUNT, (nights + 1) * 3 + 2));
        List<Candidate> sights = new ArrayList<>();
        if (theme.active()) {
            List<Attraction> rows = perGugun(region, SIGHT_COUNT, (gugun, n) -> attractionMapper.selectThemedCandidates(
                    region.sidoCode(), gugun, theme.keywords(), theme.types(), n, (int) seed));
            // 전통시장이 후보를 도배하지 않도록 테마 후보 안 시장은 최대 2곳으로 제한한다
            int marketCount = 0;
            for (Attraction a : rows) {
                if (!hasPosition(a)) {
                    continue;
                }
                if (a.getTitle() != null && a.getTitle().contains("시장")) {
                    if (marketCount >= (foodie ? 4 : 2)) {
                        continue;
                    }
                    marketCount++;
                }
                sights.add(toCandidate(a));
            }
        }
        sights.addAll(pickDefaults(region, SIGHTS, Math.max(SIGHT_COUNT, sightCount), seed, List.of()));
        picked.addAll(sights.stream().filter(distinctByNo()).limit(sightCount).toList());
        picked.addAll(pickDefaults(region, FOOD, foodCount, seed, req.avoid()));
        if (foodie) {
            picked.addAll(perGugun(region, FOODIE_CAFE_COUNT, (gugun, n) -> CandidatePicker.pick(attractionMapper
                    .selectByWords(region.sidoCode(), gugun, FOOD.getFirst(), WantFinder.CAFE_WORDS, POOL_PER_TYPE).stream()
                    .filter(CandidateCollector::hasPosition).map(CandidateCollector::toCandidate)
                    .filter(c -> ItineraryRoutePlanner.isDessertOrCafe(c.name())
                            && !FoodAvoid.blocks(req.avoid(), c)).toList(), n, seed)));
        }
        int stayTarget = Math.max(STAY_COUNT, Math.min(5, nights + 1));
        picked.addAll(pickDefaults(region, STAY, stayTarget, seed, List.of()));
        return picked.stream().filter(distinctByNo()).limit(nights > 2 ? LONG_MAX_CANDIDATES : MAX_CANDIDATES).toList();
    }

    /** 여러 구군 여행이면 구군마다 나눠 조회해 번갈아 섞는다 (한 구군이 후보를 다 차지하지 않게). 아니면 한 번만 조회한다 */
    private static <T> List<T> perGugun(RegionScope region, int n, BiFunction<Integer, Integer, List<T>> source) {
        if (!region.multi()) {
            return source.apply(region.gugunCode(), n);
        }
        int each = Math.ceilDiv(n, region.gugunCodes().size());
        List<List<T>> groups = region.gugunCodes().stream().map(code -> source.apply(code, each)).toList();
        List<T> out = new ArrayList<>();
        for (int i = 0; i < each; i++) {
            for (List<T> g : groups) {
                if (i < g.size()) {
                    out.add(g.get(i));
                }
            }
        }
        return out;
    }

    private List<Candidate> pickDefaults(RegionScope region, List<Integer> types, int n, long seed, List<String> avoid) {
        return perGugun(region, n, (gugun, count) -> pickDefaults(region.sidoCode(), gugun, types, count, seed, avoid));
    }

    /** 후보를 넉넉히(300) 받아 구군별로 고르게 뽑는다. 이미지 있는 곳을 먼저 뽑고, 모자라면 이미지 없는 곳으로 채운다. */
    private List<Candidate> pickDefaults(int sidoCode, Integer gugunCode, List<Integer> types, int n, long seed,
            List<String> avoid) {
        List<Attraction> rows = attractionMapper.selectPopularCandidates(sidoCode, gugunCode, types, POOL_PER_TYPE,
                (int) seed);
        List<Candidate> withImage = new ArrayList<>();
        List<Candidate> noImage = new ArrayList<>();
        for (Attraction a : rows) {
            if (!hasPosition(a) || FoodAvoid.blocks(avoid, toCandidate(a))) {
                continue;
            }
            boolean image = a.getFirstImage1() != null && !a.getFirstImage1().isBlank();
            (image ? withImage : noImage).add(toCandidate(a));
        }
        List<Candidate> out = new ArrayList<>(CandidatePicker.pick(withImage, n, seed));
        if (out.size() < n) {
            out.addAll(CandidatePicker.pick(noImage, n - out.size(), seed));
        }
        return out;
    }

    /** 종류로 부탁한 곳("애월 카페")마다 맞는 장소를 찾는다 */
    public List<WantFinder.Found> findWants(NormalizedRequest req) {
        WantFinder finder = new WantFinder(attractionMapper);
        try {
            return req.wants().stream().map(w -> finder.find(w, req.region(), req.avoid())).toList();
        } catch (RuntimeException e) {
            log.warn("부탁한 종류의 장소 조회 실패: {}", e.getClass().getSimpleName());
            throw new AiStepException("부탁한 종류의 장소를 찾지 못했어요", e);
        }
    }

    /** 이 위치 근처 음식점 (약 13km 안, 가까운 순). 조회하지 못하면 빈 목록 */
    public List<Candidate> restaurantsNear(NormalizedRequest req, Candidate here) {
        RegionScope region = req.region();
        try {
            return attractionMapper.selectNearbyRestaurants(region.sidoCode(), region.gugunCode(), here.lat(), here.lng(),
                    0.12, 40).stream().filter(a -> region.covers(a.getSiGunGuCode())).filter(CandidateCollector::hasPosition)
                    .map(CandidateCollector::toCandidate).filter(c -> !FoodAvoid.blocks(req.avoid(), c)).toList();
        } catch (RuntimeException e) {
            log.warn("주변 음식점 조회 실패: {}", e.getClass().getSimpleName());
            return List.of();
        }
    }

    /** 사용자가 말한 장소를 이름마다 1곳씩 찾는다. 못 찾은 이름은 notes 에 남긴다. */
    private List<Candidate> findRequestedPlaces(NormalizedRequest req, List<String> notes) {
        List<Candidate> found = new ArrayList<>();
        if (req.places() == null) {
            return found;
        }
        for (String name : req.places()) {
            List<Attraction> hit = attractionMapper.selectByTitleKeyword(req.region().sidoCode(), name, 1);
            if (hit.isEmpty()) {
                synchronized (notes) {
                    notes.add("'" + name + "'은(는) 여행지 자료에서 찾지 못했어요");
                }
            } else {
                found.add(toCandidate(hit.get(0)));
            }
        }
        return found;
    }

    /** 좌표가 있고 한국 안인지. 원본 자료에 좌표가 남중국해로 잘못 적힌 관광지가 있어 범위도 본다 */
    static boolean hasPosition(Attraction a) {
        return a.getLatitude() != null && a.getLongitude() != null
                && a.getLatitude() >= 33 && a.getLatitude() <= 39
                && a.getLongitude() >= 124 && a.getLongitude() <= 132;
    }

    static Candidate toCandidate(Attraction a) {
        return new Candidate(a.getNo(), a.getTitle(), a.getContentTypeId() == null ? 0 : a.getContentTypeId(),
                a.getLatitude(), a.getLongitude(), a.getSiGunGuCode(), a.getAddr1(),
                a.getPopularity() == null ? 0 : a.getPopularity());
    }

    private static java.util.function.Predicate<Candidate> distinctByNo() {
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        return c -> seen.add(c.attractionNo());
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
