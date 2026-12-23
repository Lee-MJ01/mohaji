package com.ssafy.bu0305.ai.itinerary;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.itinerary.ItineraryDraft.Move;
import com.ssafy.bu0305.ai.tool.IntercityRides;
import com.ssafy.bu0305.ai.tool.IntercityRides.Endpoint;
import com.ssafy.bu0305.ai.tool.IntercityRides.Run;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.RouteDtos.OptionsRequest;
import com.ssafy.bu0305.model.dto.RouteDtos.OptionsResponse;
import com.ssafy.bu0305.model.dto.RouteDtos.Point;
import com.ssafy.bu0305.model.dto.RouteDtos.RouteOption;
import com.ssafy.bu0305.model.dto.TransitDtos.TransitOption;
import com.ssafy.bu0305.model.mapper.AttractionMapper;
import com.ssafy.bu0305.model.service.RouteService;
import com.ssafy.bu0305.util.GeoUtil;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;

/**
 * 여러 도시 일정의 도시 사이 이동편을 찾는다.
 * D2: 기본 열차 → 없으면 고속·시외버스, CAR 는 자동차, 제주가 끼면 항상 비행기, 말에 "버스로"가 있으면 버스.
 * D3: 날짜가 없거나 해당 날짜 시간표를 못 받으면 오늘 시간표를 참고(reference=true)로 쓴다.
 * D4: 시간표를 전혀 못 받거나 시간 초과(10초)면 직선거리로 어림(estimated=true)하고 역·시각은 지어내지 않는다.
 */
@Slf4j
@Component
public class CityTransit {

    static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final int JEJU_SIDO = 39;
    private static final int JEJU_FLIGHT_MIN = 70;
    private static final int WINDOW_FROM = 8 * 60;
    private static final int WINDOW_TO = 10 * 60 + 30;
    private static final int CAR_DEP_MIN = 9 * 60;
    private static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("HH:mm");
    private static final Pattern BUS_SAID = Pattern.compile("버스로|고속버스|시외버스|버스\\s*타고");

    /** 17개 시도 대표 좌표 (구군 좌표가 없을 때 사용) */
    private static final Map<Integer, double[]> SIDO_CENTER = Map.ofEntries(
            Map.entry(1, new double[] { 37.5665, 126.9780 }), // 서울
            Map.entry(2, new double[] { 37.4563, 126.7052 }), // 인천
            Map.entry(3, new double[] { 36.3504, 127.3845 }), // 대전
            Map.entry(4, new double[] { 35.8714, 128.6014 }), // 대구
            Map.entry(5, new double[] { 35.1595, 126.8526 }), // 광주
            Map.entry(6, new double[] { 35.1796, 129.0756 }), // 부산
            Map.entry(7, new double[] { 35.5384, 129.3114 }), // 울산
            Map.entry(8, new double[] { 36.4801, 127.2890 }), // 세종
            Map.entry(31, new double[] { 37.2750, 127.0095 }), // 경기
            Map.entry(32, new double[] { 37.8813, 127.7298 }), // 강원
            Map.entry(33, new double[] { 36.6357, 127.4912 }), // 충북
            Map.entry(34, new double[] { 36.6588, 126.6728 }), // 충남
            Map.entry(35, new double[] { 36.5760, 128.5056 }), // 경북
            Map.entry(36, new double[] { 35.2383, 128.6924 }), // 경남
            Map.entry(37, new double[] { 35.8203, 127.1088 }), // 전북
            Map.entry(38, new double[] { 34.8161, 126.4629 }), // 전남
            Map.entry(39, new double[] { 33.4996, 126.5312 }) // 제주
    );

    /** 동시 조회용 입력 한 건 */
    public record Query(int dayNo, RegionScope from, RegionScope to, LocalDate dateOrNull, String transport,
            String said) {
    }

    private final IntercityRides intercity;
    private final RouteService routeService;
    private final AttractionMapper attractionMapper;
    private final Clock clock;
    private final Executor executor;
    private final Duration timeout;
    private final ExecutorService ownedPool;

    @Autowired
    public CityTransit(IntercityRides intercity, RouteService routeService, AttractionMapper attractionMapper,
            Clock clock) {
        this(intercity, routeService, attractionMapper, clock, newPool(), TIMEOUT, true);
    }

    /** 테스트용 생성자 (실행기·제한 시간 지정) */
    CityTransit(IntercityRides intercity, RouteService routeService, AttractionMapper attractionMapper,
            Clock clock, Executor executor, Duration timeout) {
        this(intercity, routeService, attractionMapper, clock, executor, timeout, false);
    }

    private CityTransit(IntercityRides intercity, RouteService routeService, AttractionMapper attractionMapper,
            Clock clock, Executor executor, Duration timeout, boolean owned) {
        this.intercity = intercity;
        this.routeService = routeService;
        this.attractionMapper = attractionMapper;
        this.clock = clock;
        this.executor = executor;
        this.timeout = timeout;
        this.ownedPool = owned ? (ExecutorService) executor : null;
    }

    private static ExecutorService newPool() {
        AtomicInteger n = new AtomicInteger();
        return Executors.newFixedThreadPool(4, r -> {
            Thread t = new Thread(r, "city-transit-" + n.incrementAndGet());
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

    /** 이동 여러 개를 동시에 찾는다 (각각 최대 10초, 예외 없음) */
    public List<Move> findAll(List<Query> queries) {
        if (queries == null || queries.isEmpty()) {
            return List.of();
        }
        List<CompletableFuture<Move>> futures = queries.stream()
                .map(q -> findAsync(q.dayNo(), q.from(), q.to(), q.dateOrNull(), q.transport(), q.said()))
                .toList();
        return futures.stream().map(CompletableFuture::join).toList();
    }

    /** 도시 사이 이동편 한 건을 찾는다 (최대 10초, 실패·초과 시 어림값) */
    public Move find(int dayNo, RegionScope from, RegionScope to, LocalDate dateOrNull, String transport,
            String said) {
        return findAsync(dayNo, from, to, dateOrNull, transport, said).join();
    }

    private CompletableFuture<Move> findAsync(int dayNo, RegionScope from, RegionScope to, LocalDate dateOrNull,
            String transport, String said) {
        return CompletableFuture.supplyAsync(() -> lookup(dayNo, from, to, dateOrNull, transport, said), executor)
                .orTimeout(timeout.toMillis(), TimeUnit.MILLISECONDS)
                .exceptionally(e -> {
                    log.warn("도시 이동편 조회 실패({} → {}): {}", from.name(), to.name(), e.getClass().getSimpleName());
                    return estimate(dayNo, from, to, transport, said);
                });
    }

    private Move lookup(int dayNo, RegionScope from, RegionScope to, LocalDate dateOrNull, String transport,
            String said) {
        Endpoint fromEp = endpoint(from);
        Endpoint toEp = endpoint(to);
        boolean jeju = from.sidoCode() == JEJU_SIDO || to.sidoCode() == JEJU_SIDO;
        if (jeju) {
            return findFlight(dayNo, from, to, fromEp, toEp, dateOrNull);
        }
        if ("CAR".equals(transport)) {
            return findCar(dayNo, from, to, fromEp, toEp);
        }
        boolean busOnly = wantsBus(said);
        if (busOnly) {
            Move bus = findBus(dayNo, from, to, fromEp, toEp, dateOrNull);
            return bus != null ? bus : estimate(dayNo, from, to, transport, said, fromEp, toEp);
        }
        Move train = findTrain(dayNo, from, to, fromEp, toEp, dateOrNull);
        if (train != null) {
            return train;
        }
        Move bus = findBus(dayNo, from, to, fromEp, toEp, dateOrNull);
        return bus != null ? bus : estimate(dayNo, from, to, transport, said, fromEp, toEp);
    }

    private Move findFlight(int dayNo, RegionScope from, RegionScope to, Endpoint fromEp, Endpoint toEp,
            LocalDate dateOrNull) {
        boolean toJeju = to.sidoCode() == JEJU_SIDO;
        Endpoint land = toJeju ? fromEp : toEp;
        LocalDate today = LocalDate.now(clock);
        LocalDate queryDate = dateOrNull == null ? today : dateOrNull;
        boolean forcedRef = dateOrNull == null;
        long lastCall = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(Math.max(1000, timeout.toMillis() - 500));

        Run picked = tryPick(() -> intercity.flightRuns(land, toJeju, queryDate, lastCall));
        if (picked == null && dateOrNull != null && !dateOrNull.equals(today)) {
            picked = tryPick(() -> intercity.flightRuns(land, toJeju, today, lastCall));
            forcedRef = true;
        }
        if (picked == null) {
            return new Move(dayNo, from.name(), to.name(), "AIR", null, null, null, null, null, null, null, null,
                    JEJU_FLIGHT_MIN, null, true, false);
        }
        return toMove(dayNo, from.name(), to.name(), picked, forcedRef);
    }

    private Move findCar(int dayNo, RegionScope from, RegionScope to, Endpoint fromEp, Endpoint toEp) {
        try {
            OptionsResponse res = routeService.options(new OptionsRequest(
                    new Point(fromEp.lat(), fromEp.lng()), new Point(toEp.lat(), toEp.lng()), "CAR"));
            RouteOption o = res == null || res.options() == null || res.options().isEmpty() ? null
                    : res.options().getFirst();
            if (o != null && o.minutes() > 0 && !o.estimated()) {
                int arrMin = CAR_DEP_MIN + o.minutes();
                return new Move(dayNo, from.name(), to.name(), "CAR", null, null, null, null, null, null,
                        formatTime(CAR_DEP_MIN), formatTime(arrMin), o.minutes(), o.fare(), false, false);
            }
            int estMin = o != null && o.minutes() > 0 ? roundUp5(o.minutes())
                    : estimateCarMinutes(GeoUtil.km(fromEp.lat(), fromEp.lng(), toEp.lat(), toEp.lng()));
            return new Move(dayNo, from.name(), to.name(), "CAR", null, null, null, null, null, null, null, null,
                    estMin, null, true, false);
        } catch (RuntimeException e) {
            int estMin = estimateCarMinutes(GeoUtil.km(fromEp.lat(), fromEp.lng(), toEp.lat(), toEp.lng()));
            return new Move(dayNo, from.name(), to.name(), "CAR", null, null, null, null, null, null, null, null,
                    estMin, null, true, false);
        }
    }

    private Move findTrain(int dayNo, RegionScope from, RegionScope to, Endpoint fromEp, Endpoint toEp,
            LocalDate dateOrNull) {
        LocalDate today = LocalDate.now(clock);
        LocalDate queryDate = dateOrNull == null ? today : dateOrNull;
        boolean forcedRef = dateOrNull == null;
        long totalMs = timeout.toMillis();
        long enough = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(Math.min(6000, Math.max(500, totalMs * 2 / 3)));
        long lastCall = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(Math.max(800, totalMs - 500));

        Run picked = tryPick(() -> intercity.trainRuns(fromEp, toEp, queryDate, enough, lastCall));
        if (picked == null && dateOrNull != null && !dateOrNull.equals(today)) {
            picked = tryPick(() -> intercity.trainRuns(fromEp, toEp, today, enough, lastCall));
            forcedRef = true;
        }
        return picked == null ? null : toMove(dayNo, from.name(), to.name(), picked, forcedRef);
    }

    private Move findBus(int dayNo, RegionScope from, RegionScope to, Endpoint fromEp, Endpoint toEp,
            LocalDate dateOrNull) {
        LocalDate today = LocalDate.now(clock);
        LocalDate queryDate = dateOrNull == null ? today : dateOrNull;
        boolean forcedRef = dateOrNull == null;

        Run picked = tryPick(() -> intercity.busRuns(fromEp, toEp, queryDate));
        if (picked == null && dateOrNull != null && !dateOrNull.equals(today)) {
            picked = tryPick(() -> intercity.busRuns(fromEp, toEp, today));
            forcedRef = true;
        }
        return picked == null ? null : toMove(dayNo, from.name(), to.name(), picked, forcedRef);
    }

    private static Run tryPick(java.util.function.Supplier<List<Run>> source) {
        try {
            return pickBest(source.get());
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * 고르는 법: "심야" 제외. 08:00~10:30 출발 중 도착이 가장 빠른 편(같으면 짧은 편).
     * 없으면 08:00 이후 가장 이른 편, 그것도 없으면 아무 편 중 도착이 가장 빠른 편.
     */
    static Run pickBest(List<Run> runs) {
        if (runs == null || runs.isEmpty()) {
            return null;
        }
        List<Run> valid = runs.stream()
                .filter(r -> r != null && r.option() != null && r.option().minutes() != null && r.option().minutes() > 0)
                .filter(r -> !isNight(r.option().carrier()))
                .toList();
        if (valid.isEmpty()) {
            return null;
        }
        List<Run> inWindow = valid.stream()
                .filter(r -> depMin(r.option()) >= WINDOW_FROM && depMin(r.option()) <= WINDOW_TO)
                .toList();
        if (!inWindow.isEmpty()) {
            return inWindow.stream()
                    .min(Comparator.comparingInt((Run r) -> arrMin(r.option()))
                            .thenComparingInt(r -> r.option().minutes()))
                    .orElse(null);
        }
        List<Run> afterEight = valid.stream()
                .filter(r -> depMin(r.option()) >= WINDOW_FROM)
                .toList();
        if (!afterEight.isEmpty()) {
            return afterEight.stream()
                    .min(Comparator.comparingInt((Run r) -> depMin(r.option()))
                            .thenComparingInt(r -> arrMin(r.option()))
                            .thenComparingInt(r -> r.option().minutes()))
                    .orElse(null);
        }
        return valid.stream()
                .min(Comparator.comparingInt((Run r) -> arrMin(r.option()))
                        .thenComparingInt(r -> r.option().minutes()))
                .orElse(null);
    }

    private static boolean isNight(String carrier) {
        return carrier != null && carrier.contains("심야");
    }

    private static int depMin(TransitOption o) {
        LocalDateTime dep = o.depTime();
        return dep == null ? -1 : dep.getHour() * 60 + dep.getMinute();
    }

    private static int arrMin(TransitOption o) {
        int dep = depMin(o);
        if (o.arrTime() != null) {
            int arr = o.arrTime().getHour() * 60 + o.arrTime().getMinute();
            return dep >= 0 && arr < dep ? arr + 24 * 60 : arr;
        }
        return dep >= 0 ? dep + o.minutes() : o.minutes();
    }

    private static Move toMove(int dayNo, String from, String to, Run run, boolean forcedRef) {
        TransitOption o = run.option();
        String carrier = cleanCarrier(o.carrier());
        String depTime = o.depTime() == null ? null : o.depTime().toLocalTime().format(HHMM);
        String arrTime = o.arrTime() != null ? o.arrTime().toLocalTime().format(HHMM)
                : (o.depTime() != null && o.minutes() != null ? formatTime(depMin(o) + o.minutes()) : null);
        return new Move(dayNo, from, to, run.mode(), carrier, blankToNull(o.vehicleNo()),
                blankToNull(run.depId()), blankToNull(o.depName()), blankToNull(run.arrId()), blankToNull(o.arrName()),
                depTime, arrTime, o.minutes(), o.fare(), false, forcedRef || run.reference());
    }

    private Move estimate(int dayNo, RegionScope from, RegionScope to, String transport, String said) {
        return estimate(dayNo, from, to, transport, said, endpoint(from), endpoint(to));
    }

    /** D4 어림: 제주 비행기 70분, 그 밖은 열차 km×1.3÷130+30분 / 버스 ÷75+20분, 5분 올림. mode 는 TRANSIT(제주만 AIR, CAR 는 CAR) */
    private static Move estimate(int dayNo, RegionScope from, RegionScope to, String transport, String said,
            Endpoint fromEp, Endpoint toEp) {
        boolean jeju = from.sidoCode() == JEJU_SIDO || to.sidoCode() == JEJU_SIDO;
        if (jeju) {
            return new Move(dayNo, from.name(), to.name(), "AIR", null, null, null, null, null, null, null, null,
                    JEJU_FLIGHT_MIN, null, true, false);
        }
        double km = GeoUtil.km(fromEp.lat(), fromEp.lng(), toEp.lat(), toEp.lng());
        if ("CAR".equals(transport)) {
            return new Move(dayNo, from.name(), to.name(), "CAR", null, null, null, null, null, null, null, null,
                    estimateCarMinutes(km), null, true, false);
        }
        double raw = wantsBus(said) ? (km * 1.3 / 75.0) * 60.0 + 20.0 : (km * 1.3 / 130.0) * 60.0 + 30.0;
        return new Move(dayNo, from.name(), to.name(), "TRANSIT", null, null, null, null, null, null, null, null,
                roundUp5(raw), null, true, false);
    }

    private static int estimateCarMinutes(double km) {
        return roundUp5((km * 1.3 / 80.0) * 60.0 + 15.0);
    }

    static int roundUp5(double minutes) {
        return Math.max(5, ((int) Math.ceil(minutes / 5.0)) * 5);
    }

    static boolean wantsBus(String said) {
        return said != null && BUS_SAID.matcher(said).find();
    }

    private Endpoint endpoint(RegionScope scope) {
        double[] xy = coords(scope);
        String name = scope.name() == null ? "" : scope.name().trim();
        String[] parts = name.split("\\s+");
        String sidoName = parts.length > 0 ? parts[0] : name;
        String city = scope.sidoCode() <= 8 || parts.length < 2 ? sidoName : parts[1].split(RegionScope.GUGUN_JOIN)[0];
        return new Endpoint(scope.sidoCode(), city, sidoName, xy[0], xy[1]);
    }

    double[] coords(RegionScope scope) {
        if (scope.gugunCode() != null && attractionMapper != null) {
            try {
                List<Attraction> rows = attractionMapper.selectPopularCandidates(scope.sidoCode(), scope.gugunCode(),
                        List.of(12, 14), 5, 1);
                if (rows != null) {
                    for (Attraction a : rows) {
                        if (CandidateCollector.hasPosition(a)) {
                            return new double[] { a.getLatitude(), a.getLongitude() };
                        }
                    }
                }
            } catch (RuntimeException e) {
                // 시도 대표 좌표로 대체
            }
        }
        return SIDO_CENTER.getOrDefault(scope.sidoCode(), new double[] { 36.3504, 127.3845 });
    }

    private static String cleanCarrier(String carrier) {
        if (carrier == null || carrier.isBlank()) {
            return null;
        }
        String clean = carrier.replaceAll("[(].*?[)]", "").strip();
        return clean.isEmpty() ? null : clean;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    private static String formatTime(int minutes) {
        int clamped = Math.floorMod(minutes, 24 * 60);
        return LocalTime.ofSecondOfDay(clamped * 60L).format(HHMM);
    }
}
