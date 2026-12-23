package com.ssafy.bu0305.model.service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.springframework.stereotype.Service;

import com.ssafy.bu0305.config.EnjoyTripProperties;
import com.ssafy.bu0305.external.EvChargerClient;
import com.ssafy.bu0305.model.dto.EvChargerResponse;
import com.ssafy.bu0305.model.dto.EvStation;
import com.ssafy.bu0305.model.dto.RawCharger;
import com.ssafy.bu0305.util.EvDistricts;
import com.ssafy.bu0305.util.GeoUtil;
import com.ssafy.bu0305.util.TtlCache;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class EvChargerServiceImpl implements EvChargerService {

    private static final int MAX_STATIONS = 50;

    /** 처음 보는 시군구는 이만큼씩 함께 받는다 (서버 메모리가 작아 한꺼번에 받지 않는다) */
    private static final int PARALLEL = 3;
    /** 메모리에 남겨 둘 시군구 수 */
    private static final int MAX_DISTRICTS = 80;

    private final EvChargerClient client;
    private final EnjoyTripProperties props;

    /** 이 시간이 지나면 다음 조회 때 뒤에서 새로 받는다 (상태가 자주 바뀌므로 짧게) */
    static final Duration FRESH = Duration.ofMinutes(5);
    long freshMs = FRESH.toMillis(); // 테스트에서 줄인다
    /** 처음 보는 지역은 이만큼만 기다리고, 넘으면 받은 만큼 또는 샘플을 보여 준다 */
    long firstWaitMs = 8000; // 테스트에서 줄인다
    static final String LOADING_NOTICE = "실시간 충전소 정보를 받아 오는 중이라 예시 정보를 보여 드려요. 잠시 뒤 다시 보면 실제 정보가 나와요.";
    static final String FAILED_NOTICE = "실시간 충전소 정보를 불러오지 못해 예시 정보를 보여 드려요.";
    static final String PARTIAL_NOTICE = "주변 일부 지역은 아직 받아 오지 못했어요. 잠시 뒤 다시 보면 모두 나와요.";

    /** 샘플 JSON 캐시 */
    private final TtlCache<String, List<RawCharger>> cache = new TtlCache<>(Duration.ofHours(24), 2);
    /** 시군구별 마지막으로 받은 실제 데이터 (오래돼도 새로 받는 동안 그대로 보여 준다) */
    private final Map<String, Snapshot> last = new ConcurrentHashMap<>();
    /** 시군구별 진행 중인 요청 (같은 곳을 동시에 두 번 받지 않는다) */
    private final Map<String, CompletableFuture<List<EvStation>>> inflight = new ConcurrentHashMap<>();
    private final ExecutorService pool = Executors.newFixedThreadPool(PARALLEL, Thread.ofVirtual().factory());

    private record Snapshot(List<EvStation> stations, long at) {
    }

    @Override
    public EvChargerResponse stations(double lat, double lng, double radiusKm) {
        double radius = Math.min(Math.max(radiusKm, 1), 20);
        String key = props.api().dataGoKrKey();
        boolean mock = props.api().mock() || key == null || key.isBlank();

        if (mock) {
            return new EvChargerResponse(true, group(sample(), lat, lng, radius));
        }
        // 가까운 시군구부터 모으고, 이미 찾은 50곳보다 먼 시군구는 받지 않는다
        List<EvDistricts.Near> districts = EvDistricts.within(lat, lng, radius);
        List<EvStation> found = new ArrayList<>();
        long deadline = System.currentTimeMillis() + firstWaitMs;
        boolean loaded = districts.isEmpty();
        boolean late = false;
        boolean failed = false;
        for (int i = 0; i < districts.size(); i += PARALLEL) {
            List<EvStation> nearest = near(found, lat, lng, radius);
            if (nearest.size() == MAX_STATIONS && nearest.getLast().distanceKm() + 0.05 < districts.get(i).km()) {
                break;
            }
            List<String> codes = districts.subList(i, Math.min(i + PARALLEL, districts.size())).stream()
                    .map(EvDistricts.Near::zscode).toList();
            List<CompletableFuture<List<EvStation>>> waiting = codes.stream().map(z -> load(z, key)).toList();
            for (CompletableFuture<List<EvStation>> f : waiting) {
                try {
                    found.addAll(f.get(Math.max(0, deadline - System.currentTimeMillis()), TimeUnit.MILLISECONDS));
                    loaded = true;
                } catch (TimeoutException e) {
                    late = true;
                } catch (ExecutionException e) {
                    failed = true;
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    failed = true;
                }
            }
            if (late) {
                break;
            }
        }
        if (!loaded) {
            return new EvChargerResponse(true, group(sample(), lat, lng, radius), late ? LOADING_NOTICE : FAILED_NOTICE);
        }
        return new EvChargerResponse(false, near(found, lat, lng, radius), late || failed ? PARTIAL_NOTICE : null);
    }

    /** 받아 둔 데이터가 있으면 바로 주고, 오래됐으면 뒤에서 새로 받는다 */
    private CompletableFuture<List<EvStation>> load(String zscode, String key) {
        Snapshot s = last.get(zscode);
        if (s == null) {
            return refresh(zscode, key);
        }
        if (System.currentTimeMillis() - s.at() > freshMs) {
            refresh(zscode, key);
        }
        return CompletableFuture.completedFuture(s.stations());
    }

    private List<RawCharger> sample() {
        return cache.get("sample", client::loadSample);
    }

    /** 시군구 전체를 뒤에서 받는다. 이미 받는 중이면 그 요청을 같이 기다린다 */
    CompletableFuture<List<EvStation>> refresh(String zscode, String key) {
        return inflight.compute(zscode, (z, cur) -> cur != null && !cur.isDone() ? cur
                : CompletableFuture.supplyAsync(() -> summarize(client.fetch(z, key)), pool).whenCompleteAsync((data, err) -> {
                    if (data != null) {
                        remember(z, data);
                    } else {
                        log.warn("충전소 정보 받기 실패 (zscode {}): {}", z, err == null ? "응답 없음" : err.getClass().getSimpleName());
                    }
                }, pool)); // compute 안에서 맵을 다시 고치지 않도록 다른 스레드에서
    }

    private synchronized void remember(String zscode, List<EvStation> stations) {
        if (last.size() >= MAX_DISTRICTS && !last.containsKey(zscode)) {
            last.entrySet().stream().min(Comparator.comparingLong(e -> e.getValue().at()))
                    .map(Map.Entry::getKey).ifPresent(old -> {
                        last.remove(old);
                        inflight.remove(old);
                    });
        }
        last.put(zscode, new Snapshot(stations, System.currentTimeMillis()));
    }

    /** 반경 필터 → statId 로 묶기 → 거리순 최대 50곳 (순수 함수, 테스트 대상) */
    static List<EvStation> group(List<RawCharger> raw, double lat, double lng, double radiusKm) {
        return near(summarize(raw), lat, lng, radiusKm);
    }

    /** 반경 안의 충전소를 가까운 순으로 최대 50곳 */
    private static List<EvStation> near(List<EvStation> stations, double lat, double lng, double radiusKm) {
        record Hit(EvStation s, double km) {
        }
        return stations.stream().map(s -> new Hit(s, GeoUtil.km(lat, lng, s.lat(), s.lng())))
                .filter(h -> h.km() <= radiusKm).sorted(Comparator.comparingDouble(Hit::km)).limit(MAX_STATIONS)
                .map(h -> h.s().withDistance(Math.round(h.km() * 10) / 10.0)).toList();
    }

    /** 충전기를 충전소(statId)별로 묶는다. 거리는 0 으로 둔다 */
    private static List<EvStation> summarize(List<RawCharger> raw) {
        Map<String, List<RawCharger>> byStat = new LinkedHashMap<>();
        for (RawCharger c : raw) {
            if (c.statId() == null || c.lat() == null || c.lng() == null) {
                continue;
            }
            byStat.computeIfAbsent(c.statId(), k -> new ArrayList<>()).add(c);
        }
        List<EvStation> out = new ArrayList<>();
        for (List<RawCharger> list : byStat.values()) {
            RawCharger f = list.get(0);
            double sLat;
            double sLng;
            try {
                sLat = Double.parseDouble(f.lat());
                sLng = Double.parseDouble(f.lng());
            } catch (NumberFormatException e) {
                continue;
            }
            int available = (int) list.stream().filter(c -> "2".equals(c.stat())).count();
            int charging = (int) list.stream().filter(c -> "3".equals(c.stat())).count();
            int broken = (int) list.stream().filter(c -> "1".equals(c.stat()) || "4".equals(c.stat()) || "5".equals(c.stat())).count();
            boolean fast = list.stream().anyMatch(c -> c.chgerType() != null && !"02".equals(c.chgerType()));
            String state = available > 0 ? "ok" : charging > 0 ? "use" : "off";
            out.add(new EvStation(f.statId(), f.statNm(), f.addr(), sLat, sLng, f.useTime(), f.busiNm(), list.size(),
                    available, charging, broken, fast, 0, state));
        }
        return out;
    }
}
