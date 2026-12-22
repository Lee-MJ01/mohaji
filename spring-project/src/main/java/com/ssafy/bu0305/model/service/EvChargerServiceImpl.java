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
import com.ssafy.bu0305.model.mapper.HotplaceMapper;
import com.ssafy.bu0305.util.GeoUtil;
import com.ssafy.bu0305.util.SidoZcode;
import com.ssafy.bu0305.util.TtlCache;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class EvChargerServiceImpl implements EvChargerService {

    private static final int MAX_STATIONS = 50;

    private final EvChargerClient client;
    private final EnjoyTripProperties props;
    private final HotplaceMapper hotplaceMapper; // 좌표 → 시도 추정(nearestSido) 재사용

    /** 이 시간이 지나면 다음 조회 때 뒤에서 새로 받는다 (상태가 자주 바뀌므로 짧게) */
    static final Duration FRESH = Duration.ofMinutes(5);
    long freshMs = FRESH.toMillis(); // 테스트에서 줄인다
    /** 처음 받는 시도는 이만큼만 기다리고, 넘으면 샘플을 보여 준다 (시도 전체 응답이 20~30초 걸린다) */
    long firstWaitMs = 8000; // 테스트에서 줄인다
    static final String LOADING_NOTICE = "실시간 충전소 정보를 받아 오는 중이라 예시 정보를 보여 드려요. 잠시 뒤 다시 보면 실제 정보가 나와요.";
    static final String FAILED_NOTICE = "실시간 충전소 정보를 불러오지 못해 예시 정보를 보여 드려요.";

    /** 샘플 JSON 캐시 */
    private final TtlCache<String, List<RawCharger>> cache = new TtlCache<>(Duration.ofHours(24), 2);
    /** 시도별 마지막으로 받은 실제 데이터 (오래돼도 새로 받는 동안 그대로 보여 준다) */
    private final Map<String, Snapshot> last = new ConcurrentHashMap<>();
    /** 시도별 진행 중인 요청 (같은 시도를 동시에 두 번 받지 않는다) */
    private final Map<String, CompletableFuture<List<RawCharger>>> inflight = new ConcurrentHashMap<>();
    private final ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor();

    private record Snapshot(List<RawCharger> data, long at) {
    }

    @Override
    public EvChargerResponse stations(double lat, double lng, double radiusKm) {
        double radius = Math.min(Math.max(radiusKm, 1), 20);
        String key = props.api().dataGoKrKey();
        boolean mock = props.api().mock() || key == null || key.isBlank();

        if (mock) {
            return new EvChargerResponse(true, group(sample(), lat, lng, radius));
        }
        String zcode = SidoZcode.of(hotplaceMapper.nearestSido(lat, lng));
        if (zcode == null) {
            return new EvChargerResponse(false, List.of());
        }
        // 받아 둔 데이터가 있으면 바로 보여 주고, 오래됐으면 뒤에서 새로 받는다
        Snapshot s = last.get(zcode);
        if (s != null) {
            if (System.currentTimeMillis() - s.at() > freshMs) {
                refresh(zcode, key);
            }
            return new EvChargerResponse(false, group(s.data(), lat, lng, radius));
        }
        // 처음 받는 시도 : 잠깐 기다려 보고, 늦거나 실패하면 샘플 (받기는 뒤에서 계속)
        try {
            List<RawCharger> raw = refresh(zcode, key).get(firstWaitMs, TimeUnit.MILLISECONDS);
            return new EvChargerResponse(false, group(raw, lat, lng, radius));
        } catch (TimeoutException e) {
            return new EvChargerResponse(true, group(sample(), lat, lng, radius), LOADING_NOTICE);
        } catch (ExecutionException e) {
            return new EvChargerResponse(true, group(sample(), lat, lng, radius), FAILED_NOTICE);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new EvChargerResponse(true, group(sample(), lat, lng, radius), FAILED_NOTICE);
        }
    }

    private List<RawCharger> sample() {
        return cache.get("sample", client::loadSample);
    }

    /** 시도 전체를 뒤에서 받는다. 이미 받는 중이면 그 요청을 같이 기다린다 */
    CompletableFuture<List<RawCharger>> refresh(String zcode, String key) {
        return inflight.compute(zcode, (z, cur) -> cur != null && !cur.isDone() ? cur
                : CompletableFuture.supplyAsync(() -> client.fetch(z, key), pool).whenComplete((data, err) -> {
                    if (data != null) {
                        last.put(z, new Snapshot(data, System.currentTimeMillis()));
                    } else {
                        log.warn("충전소 정보 받기 실패 (zcode {}): {}", z, err == null ? "응답 없음" : err.getClass().getSimpleName());
                    }
                }));
    }

    /** 반경 필터 → statId 로 묶기 → 거리순 최대 50곳 (순수 함수, 테스트 대상) */
    static List<EvStation> group(List<RawCharger> raw, double lat, double lng, double radiusKm) {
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
            double km = GeoUtil.km(lat, lng, sLat, sLng);
            if (km > radiusKm) {
                continue;
            }
            int available = (int) list.stream().filter(c -> "2".equals(c.stat())).count();
            int charging = (int) list.stream().filter(c -> "3".equals(c.stat())).count();
            int broken = (int) list.stream().filter(c -> "1".equals(c.stat()) || "4".equals(c.stat()) || "5".equals(c.stat())).count();
            boolean fast = list.stream().anyMatch(c -> c.chgerType() != null && !"02".equals(c.chgerType()));
            String state = available > 0 ? "ok" : charging > 0 ? "use" : "off";
            out.add(new EvStation(f.statId(), f.statNm(), f.addr(), sLat, sLng, f.useTime(), f.busiNm(), list.size(),
                    available, charging, broken, fast, Math.round(km * 10) / 10.0, state));
        }
        out.sort(Comparator.comparingDouble(EvStation::distanceKm));
        return out.size() > MAX_STATIONS ? new ArrayList<>(out.subList(0, MAX_STATIONS)) : out;
    }
}
