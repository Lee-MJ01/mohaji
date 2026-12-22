package com.ssafy.bu0305.model.service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;

import org.springframework.stereotype.Service;

import com.ssafy.bu0305.config.RouteProperties;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.exception.ExternalApiException;
import com.ssafy.bu0305.external.KakaoRouteClient;
import com.ssafy.bu0305.model.dto.RouteDtos.LegRequest;
import com.ssafy.bu0305.model.dto.RouteDtos.LegsRequest;
import com.ssafy.bu0305.model.dto.RouteDtos.LegsResponse;
import com.ssafy.bu0305.model.dto.RouteDtos.OptimizeRequest;
import com.ssafy.bu0305.model.dto.RouteDtos.OptimizeResult;
import com.ssafy.bu0305.model.dto.RouteDtos.OptionsRequest;
import com.ssafy.bu0305.model.dto.RouteDtos.OptionsResponse;
import com.ssafy.bu0305.model.dto.RouteDtos.RouteOption;
import com.ssafy.bu0305.model.dto.RouteDtos.Point;
import com.ssafy.bu0305.model.dto.RouteDtos.RouteLeg;
import com.ssafy.bu0305.model.dto.RouteDtos.Stop;
import com.ssafy.bu0305.model.dto.TravelMode;
import com.ssafy.bu0305.util.GeoUtil;
import com.ssafy.bu0305.util.RouteOptimizer;
import com.ssafy.bu0305.util.TravelEstimator;
import com.ssafy.bu0305.util.TtlCache;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class RouteServiceImpl implements RouteService {

    static final int MAX_STOPS = 100;
    /** 대중교통 경로가 없을 때 도보 API 로 다시 찾아볼 거리 (직선 km) */
    static final double TRANSIT_WALK_FALLBACK_KM = 3;
    /** 카카오 동시 호출 수 */
    private static final Semaphore KAKAO_SLOTS = new Semaphore(4);

    private final KakaoRouteClient kakao;
    private final RouteProperties props;
    /** 한 번 받은 경로는 DB 에 두고 계속 같은 경로선을 보여 준다 (카카오를 다시 묻지 않음) */
    private final RouteStore store;

    /** 경로 후보 캐시 (구간·수단별 하루) */
    private final TtlCache<String, List<RouteOption>> optionCache = new TtlCache<>(Duration.ofMinutes(10), 2000);

    /** 구간 결과 캐시 (좌표 소수 5자리 ≈ 1m + 수단, 하루) — 실패는 캐시하지 않는다. 그 뒤에 DB(store) */
    private final TtlCache<String, RouteLeg> cache = new TtlCache<>(Duration.ofMinutes(10), 5000);

    @Override
    public LegsResponse legs(LegsRequest req) {
        List<LegRequest> legs = req == null || req.legs() == null ? List.of() : req.legs();
        if (legs.size() > MAX_LEGS) {
            throw ApiException.badRequest("구간은 한 번에 40개까지 계산할 수 있어요.");
        }
        legs.forEach(RouteServiceImpl::check);
        if (!props.live()) {
            return new LegsResponse(legs.stream().map(l -> estimate(l.from(), l.to(), l.mode())).toList(), false);
        }
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<RouteLeg>> futures = new ArrayList<>();
            for (LegRequest l : legs) {
                futures.add(pool.submit(() -> live(l)));
            }
            List<RouteLeg> out = new ArrayList<>();
            for (int i = 0; i < futures.size(); i++) {
                out.add(join(futures.get(i), legs.get(i)));
            }
            return new LegsResponse(out, true);
        }
    }

    /** 카카오 경로 (캐시). 경로가 없으면 대중교통은 가까울 때 도보로 한 번 더, 그래도 없으면 추정값 */
    private RouteLeg live(LegRequest l) {
        RouteLeg r = cached(l.mode(), l.from(), l.to());
        if (r == null && "TRANSIT".equals(l.mode()) && km(l.from(), l.to()) <= TRANSIT_WALK_FALLBACK_KM) {
            r = cached("WALK", l.from(), l.to());
        }
        return r != null ? r : estimate(l.from(), l.to(), l.mode());
    }

    private RouteLeg cached(String mode, Point from, Point to) {
        Point roundedFrom = rounded(from);
        Point roundedTo = rounded(to);
        // 새 키는 정밀 좌표로 받아 저장했던 예전 DB 경로와 섞이지 않는다
        String key = "v2:" + mode + ":" + k(roundedFrom) + ">" + k(roundedTo);
        RouteLeg hit = cache.get(key, () -> {
            RouteLeg saved = store.find(key).orElse(null);
            if (saved != null) {
                return saved;
            }
            try {
                KAKAO_SLOTS.acquire();
                try {
                    RouteLeg r = kakao.route(mode, roundedFrom, roundedTo, props.kakaoKey());
                    if (r != null) {
                        store.save(key, r);
                    }
                    return r != null ? r : NONE;
                } finally {
                    KAKAO_SLOTS.release();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new ExternalApiException("길찾기를 중단했어요.", e);
            }
        });
        return hit == NONE ? null : new RouteLeg(hit.mode(), hit.minutes(),
                requestMeters(hit.meters(), hit.path(), from, to, roundedFrom, roundedTo), hit.fare(),
                requestPath(hit.path(), from, to), hit.estimated());
    }

    /** "경로 없음" 도 하루 캐시해 같은 구간을 다시 묻지 않는다 */
    private static final RouteLeg NONE = new RouteLeg("NONE", 0, 0, null, List.of(), true);

    private RouteLeg join(Future<RouteLeg> f, LegRequest l) {
        try {
            return f.get();
        } catch (ExecutionException e) {
            log.warn("카카오 길찾기 실패 → 추정값 ({}): {}", l.mode(), e.getCause().getClass().getSimpleName());
            return estimate(l.from(), l.to(), l.mode());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return estimate(l.from(), l.to(), l.mode());
        }
    }

    static RouteLeg estimate(Point from, Point to, String mode) {
        double km = km(from, to);
        List<double[]> path = List.of(new double[] { from.lat(), from.lng() }, new double[] { to.lat(), to.lng() });
        return new RouteLeg(mode, TravelEstimator.minutes(km, mode), TravelEstimator.meters(km, mode), null, path, true);
    }

    @Override
    public OptionsResponse options(OptionsRequest req) {
        if (req == null) {
            throw ApiException.badRequest("출발지와 도착지 위치를 확인해 주세요.");
        }
        LegRequest l = new LegRequest(req.from(), req.to(), req.mode());
        check(l);
        if (!props.live()) {
            return new OptionsResponse(List.of(estimateOption(l)), false);
        }
        try {
            Point roundedFrom = rounded(l.from());
            Point roundedTo = rounded(l.to());
            List<RouteOption> list = optionCache.get(l.mode() + ":" + k(roundedFrom) + ">" + k(roundedTo), () -> {
                try {
                    KAKAO_SLOTS.acquire();
                    try {
                        return kakao.options(l.mode(), roundedFrom, roundedTo, props.kakaoKey());
                    } finally {
                        KAKAO_SLOTS.release();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new ExternalApiException("길찾기를 중단했어요.", e);
                }
            });
            List<RouteOption> options = list.stream().map(o -> new RouteOption(o.mode(), o.label(), o.minutes(),
                    requestMeters(o.meters(), o.path(), l.from(), l.to(), roundedFrom, roundedTo), o.fare(), o.taxiFare(),
                    o.transfers(), o.walkMinutes(), o.steps(), requestPath(o.path(), l.from(), l.to()), o.estimated())).toList();
            return new OptionsResponse(options.isEmpty() ? List.of(estimateOption(l)) : options, true);
        } catch (ExternalApiException e) {
            log.warn("카카오 경로 후보 실패 → 추정값 ({}): {}", l.mode(), e.getClass().getSimpleName());
            return new OptionsResponse(List.of(estimateOption(l)), true);
        }
    }

    private static RouteOption estimateOption(LegRequest l) {
        RouteLeg e = estimate(l.from(), l.to(), l.mode());
        return new RouteOption(l.mode(), "추정", e.minutes(), e.meters(), null, null, null, null, List.of(), e.path(), true);
    }

    // ------------------------------------------------------------------ 순서 최적화

    @Override
    public OptimizeResult optimize(OptimizeRequest req) {
        List<Stop> stops = req == null || req.stops() == null ? List.of() : req.stops();
        if (stops.size() > MAX_STOPS) {
            throw ApiException.badRequest("장소가 너무 많아요.");
        }
        String mode = req == null || req.mode() == null ? TravelMode.TRANSIT.name() : req.mode();
        if (!TravelMode.isValidOrNull(mode)) {
            throw ApiException.badRequest("이동 수단을 확인해 주세요.");
        }
        boolean autoWalk = req == null || !Boolean.FALSE.equals(req.autoWalk());
        Point start = req == null ? null : req.start();
        Point end = req == null ? null : req.end();
        if ((start != null && !inKorea(start)) || (end != null && !inKorea(end))) {
            throw ApiException.badRequest("앞뒤 위치를 확인해 주세요.");
        }
        // 앞뒤 위치는 맨 앞·맨 뒤에 고정된 가상 장소로 넣는다 (결과에서는 뺀다)
        int off = start != null ? 1 : 0;
        List<Stop> nodes = new ArrayList<>();
        if (start != null) {
            nodes.add(new Stop(start.lat(), start.lng(), true, null));
        }
        nodes.addAll(stops);
        if (end != null) {
            nodes.add(new Stop(end.lat(), end.lng(), true, null));
        }
        int n = nodes.size();
        boolean[] fixed = new boolean[n];
        Integer[] time = new Integer[n];
        for (int i = 0; i < n; i++) {
            Stop s = nodes.get(i);
            boolean virtual = i < off || i >= off + stops.size();
            // 앞 위치를 모르면 블록 첫 장소가 출발점이라 고정
            fixed[i] = virtual || (start == null && i == 0) || s.pinned() || s.lat() == null || s.lng() == null;
            time[i] = virtual ? null : minuteOfDay(s.visitTime());
        }
        int[][] cost = new int[n][n];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                cost[i][j] = i == j ? 0 : estimateMinutes(nodes.get(i), nodes.get(j), mode, autoWalk);
            }
        }
        int[] identity = new int[n];
        for (int i = 0; i < n; i++) {
            identity[i] = i;
        }
        RouteOptimizer.Result r = RouteOptimizer.optimize(cost, fixed, time);
        List<Integer> order = new ArrayList<>();
        for (int v : r.order()) {
            if (v >= off && v < off + stops.size()) {
                order.add(v - off);
            }
        }
        return new OptimizeResult(order, RouteOptimizer.total(cost, identity), RouteOptimizer.total(cost, r.order()), r.exact());
    }

    private static int estimateMinutes(Stop a, Stop b, String mode, boolean autoWalk) {
        if (a.lat() == null || b.lat() == null || a.lng() == null || b.lng() == null) {
            return 0;
        }
        double km = GeoUtil.km(a.lat(), a.lng(), b.lat(), b.lng());
        return TravelEstimator.minutes(km, TravelEstimator.modeFor(km, mode, autoWalk));
    }

    /** "HH:mm" 또는 "HH:mm:ss" → 분, 없거나 잘못되면 null */
    static Integer minuteOfDay(String t) {
        if (t == null || !t.matches("\\d{1,2}:\\d{2}(:\\d{2})?")) {
            return null;
        }
        String[] p = t.split(":");
        return Integer.parseInt(p[0]) * 60 + Integer.parseInt(p[1]);
    }

    // ------------------------------------------------------------------

    private static void check(LegRequest l) {
        if (l == null || l.from() == null || l.to() == null || !inKorea(l.from()) || !inKorea(l.to())) {
            throw ApiException.badRequest("출발지와 도착지 위치를 확인해 주세요.");
        }
        if (l.mode() == null || !TravelMode.isValidOrNull(l.mode())) {
            throw ApiException.badRequest("이동 수단을 확인해 주세요.");
        }
    }

    private static boolean inKorea(Point p) {
        return p.lat() >= 32 && p.lat() <= 39.5 && p.lng() >= 124 && p.lng() <= 132;
    }

    private static double km(Point a, Point b) {
        return GeoUtil.km(a.lat(), a.lng(), b.lat(), b.lng());
    }

    private static Point rounded(Point p) {
        return new Point(GeoUtil.round(p.lat(), 100_000), GeoUtil.round(p.lng(), 100_000));
    }

    /** 카카오 클라이언트가 붙인 양 끝을 현재 요청 좌표로 교체한다 */
    private static List<double[]> requestPath(List<double[]> cached, Point from, Point to) {
        if (cached.size() < 2) {
            return cached;
        }
        List<double[]> path = new ArrayList<>(cached);
        path.set(0, new double[] { from.lat(), from.lng() });
        path.set(path.size() - 1, new double[] { to.lat(), to.lng() });
        return path;
    }

    private static int requestMeters(int meters, List<double[]> path, Point from, Point to, Point roundedFrom, Point roundedTo) {
        if (path.size() < 2) {
            return meters;
        }
        double delta;
        if (path.size() == 2) {
            delta = km(from, to) - km(roundedFrom, roundedTo);
        } else {
            double[] first = path.get(1);
            double[] last = path.get(path.size() - 2);
            delta = GeoUtil.km(from.lat(), from.lng(), first[0], first[1])
                    - GeoUtil.km(roundedFrom.lat(), roundedFrom.lng(), first[0], first[1])
                    + GeoUtil.km(to.lat(), to.lng(), last[0], last[1])
                    - GeoUtil.km(roundedTo.lat(), roundedTo.lng(), last[0], last[1]);
        }
        return Math.max(0, meters + (int) Math.round(delta * 1000));
    }

    private static String k(Point p) {
        return String.format(Locale.ROOT, "%.5f,%.5f", p.lat(), p.lng());
    }
}
