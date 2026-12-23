package com.ssafy.bu0305.model.service;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.external.BusanParkingClient;
import com.ssafy.bu0305.external.KakaoLocalClient.NearPlace;
import com.ssafy.bu0305.external.PublicParkingClient;
import com.ssafy.bu0305.external.PublicParkingClient.PageResult;
import com.ssafy.bu0305.external.PublicParkingClient.PublicParking;
import com.ssafy.bu0305.model.dto.ParkingDtos.ParkingFee;

import lombok.extern.slf4j.Slf4j;

/**
 * 공공데이터 전국주차장정보표준데이터 전체 메모리 색인 (0.01도 격자 Map).
 * <ul>
 * <li>서버 시작 시 미리 받지 않고 첫 조회 요청 때 백그라운드로 전체 쪽을 차례로 적재한다.</li>
 * <li>적재 중·실패 시에는 null 을 돌려주어 편집기를 막지 않고, 실패 후 다음 요청에서 재시도한다.</li>
 * <li>24시간이 지나면 다음 요청 때 백그라운드로 다시 적재하며, 동시에 두 번 적재하지 않는다.</li>
 * <li>매칭 기준: 직선거리 100m 이내 후보 중 이름 유사도(>= 0.3)가 가장 높은 것; 유사도가 낮아도 50m 이내면 채택.</li>
 * </ul>
 */
@Slf4j
@Component
public class ParkingFeeIndex {

    static final int PAGE_SIZE = PublicParkingClient.DEFAULT_PAGE_SIZE;
    static final int MAX_PAGES = 50;
    static final long TTL_MILLIS = Duration.ofHours(24).toMillis();
    static final double MAX_MATCH_METERS = 100.0;
    static final double CLOSE_FALLBACK_METERS = 50.0;
    static final double MIN_NAME_SIMILARITY = 0.3;
    /** 적재에 실패하면 이 시간 동안은 다시 시도하지 않는다 (요청마다 20쪽을 다시 받지 않게) */
    static final long RETRY_AFTER_MILLIS = Duration.ofMinutes(10).toMillis();

    private record Snapshot(Map<Long, List<PublicParking>> grid, long loadedAtMillis) {
    }

    private final PublicParkingClient client;
    private final BusanParkingClient busanClient;
    private final Executor executor;
    private final Clock clock;
    private final AtomicBoolean loading = new AtomicBoolean(false);
    private volatile Snapshot snapshot;
    private volatile long failedAtMillis = Long.MIN_VALUE;

    @Autowired
    public ParkingFeeIndex(PublicParkingClient client, BusanParkingClient busanClient) {
        this(client, busanClient, task -> Thread.ofVirtual().name("parking-fee-index").start(task), Clock.systemUTC());
    }

    /** 테스트용 생성자 (백그라운드 실행기·시계 주입) */
    ParkingFeeIndex(PublicParkingClient client, Executor executor, Clock clock) {
        this(client, null, executor, clock);
    }

    /** 테스트용 생성자 (부산 공영주차장 포함) */
    ParkingFeeIndex(PublicParkingClient client, BusanParkingClient busanClient, Executor executor, Clock clock) {
        this.client = client;
        this.busanClient = busanClient;
        this.executor = executor;
        this.clock = clock;
    }

    /**
     * 색인에서 카카오 주차장과 일치하는 요금 정보를 찾는다.
     * 키가 없으면 조회하지 않고 null, 색인이 아직 없거나 만료됐으면 백그라운드 적재를 시작하고 null 을 돌려준다.
     */
    public ParkingFee find(NearPlace place, String serviceKey) {
        if (place == null || serviceKey == null || serviceKey.isBlank()) {
            return null;
        }
        Snapshot cur = snapshot;
        long now = clock.millis();
        boolean expired = cur == null || (now - cur.loadedAtMillis() >= TTL_MILLIS);
        if (expired) {
            if (failedAtMillis == Long.MIN_VALUE || now - failedAtMillis >= RETRY_AFTER_MILLIS) {
                triggerLoad(serviceKey);
            }
            return cur == null ? null : matchFee(place, candidatesNear(cur.grid(), place.lat(), place.lng()));
        }
        return matchFee(place, candidatesNear(cur.grid(), place.lat(), place.lng()));
    }

    /** 요금 자료가 준비됐는지. 아니면 find 의 null 은 "요금 없음"이 아니라 "아직 모름"이다 */
    public boolean ready() {
        return snapshot != null;
    }

    private void triggerLoad(String serviceKey) {
        if (!loading.compareAndSet(false, true)) {
            return;
        }
        try {
            executor.execute(() -> loadAll(serviceKey));
        } catch (RuntimeException e) {
            loading.set(false);
            log.warn("주차장 요금 색인 백그라운드 작업을 시작하지 못했어요", e);
        }
    }

    private void loadAll(String serviceKey) {
        try {
            Map<Long, List<PublicParking>> nextGrid = new HashMap<>();
            boolean loadedAny = false;
            boolean anyError = false;

            // 1) 전국주차장정보표준데이터
            try {
                PageResult first = client.fetchPage(1, PAGE_SIZE, serviceKey);
                if (!first.items().isEmpty() || first.totalCount() > 0) {
                    indexRows(nextGrid, first.items());
                    int totalPages = first.totalCount() > 0
                            ? Math.min(MAX_PAGES, (first.totalCount() + PAGE_SIZE - 1) / PAGE_SIZE)
                            : 1;
                    for (int page = 2; page <= totalPages; page++) {
                        PageResult pr = client.fetchPage(page, PAGE_SIZE, serviceKey);
                        if (pr.items().isEmpty()) {
                            break;
                        }
                        indexRows(nextGrid, pr.items());
                    }
                    loadedAny = true;
                }
            } catch (RuntimeException e) {
                anyError = true;
                log.warn("공공데이터 전국주차장 요금 색인을 불러오지 못했어요: {}", e.getClass().getSimpleName());
            }

            // 2) 부산 공영주차장 (전국 표준데이터에서 요금이 빈 부산 주차장을 보충)
            if (busanClient != null) {
                try {
                    int bSize = BusanParkingClient.DEFAULT_PAGE_SIZE;
                    PageResult bFirst = busanClient.fetchPage(1, bSize, serviceKey);
                    if (!bFirst.items().isEmpty() || bFirst.totalCount() > 0) {
                        indexRows(nextGrid, bFirst.items());
                        int bPages = bFirst.totalCount() > 0
                                ? Math.min(MAX_PAGES, (bFirst.totalCount() + bSize - 1) / bSize)
                                : 1;
                        for (int page = 2; page <= bPages; page++) {
                            PageResult pr = busanClient.fetchPage(page, bSize, serviceKey);
                            if (pr.items().isEmpty()) {
                                break;
                            }
                            indexRows(nextGrid, pr.items());
                        }
                        loadedAny = true;
                    }
                } catch (RuntimeException e) {
                    anyError = true;
                    log.warn("부산 공영주차장 요금 색인을 불러오지 못했어요: {}", e.getClass().getSimpleName());
                }
            }

            if (loadedAny) {
                snapshot = new Snapshot(nextGrid, clock.millis());
                failedAtMillis = Long.MIN_VALUE;
            } else if (anyError) {
                failedAtMillis = clock.millis();
            }
        } finally {
            loading.set(false);
        }
    }

    private static void indexRows(Map<Long, List<PublicParking>> grid, List<PublicParking> rows) {
        for (PublicParking row : rows) {
            if (row == null || row.lat() == null || row.lng() == null || row.fee() == null) {
                continue;
            }
            long key = cellKey(cell(row.lat()), cell(row.lng()));
            grid.computeIfAbsent(key, k -> new ArrayList<>()).add(row);
        }
    }

    /** 0.01도 격자에서 기준 좌표와 인접 8칸(3x3) 후보를 모두 모은다 */
    private static List<PublicParking> candidatesNear(Map<Long, List<PublicParking>> grid, double lat, double lng) {
        int baseLat = cell(lat);
        int baseLng = cell(lng);
        List<PublicParking> out = new ArrayList<>();
        for (int dl = -1; dl <= 1; dl++) {
            for (int dn = -1; dn <= 1; dn++) {
                List<PublicParking> bucket = grid.get(cellKey(baseLat + dl, baseLng + dn));
                if (bucket != null) {
                    out.addAll(bucket);
                }
            }
        }
        return out;
    }

    private static int cell(double coord) {
        return (int) Math.floor(coord * 100.0);
    }

    private static long cellKey(int latCell, int lngCell) {
        return (((long) latCell) << 32) ^ (lngCell & 0xffffffffL);
    }

    /**
     * 직선거리 100m 이내 후보 중 이름 유사도(>= 0.3)가 가장 높은 것을 우선 선택하고,
     * 유사도 0.3 이상인 후보가 없더라도 50m 이내 후보가 있으면 가장 가까운 것을 채택한다.
     */
    static ParkingFee matchFee(NearPlace place, List<PublicParking> candidates) {
        if (place == null || candidates == null || candidates.isEmpty()) {
            return null;
        }
        ParkingFee bestByName = null;
        double bestSim = -1.0;
        double bestNameDist = Double.MAX_VALUE;

        ParkingFee bestClose = null;
        double bestCloseDist = Double.MAX_VALUE;
        double bestCloseSim = -1.0;

        for (PublicParking c : candidates) {
            if (c.fee() == null || c.lat() == null || c.lng() == null) {
                continue;
            }
            double dist = haversineMeters(place.lat(), place.lng(), c.lat(), c.lng());
            if (dist > MAX_MATCH_METERS) {
                continue;
            }
            double sim = nameSimilarity(place.name(), c.name());
            if (sim >= MIN_NAME_SIMILARITY) {
                if (sim > bestSim || (sim == bestSim && dist < bestNameDist)) {
                    bestSim = sim;
                    bestNameDist = dist;
                    bestByName = c.fee();
                }
            } else if (dist <= CLOSE_FALLBACK_METERS) {
                if (dist < bestCloseDist || (dist == bestCloseDist && sim > bestCloseSim)) {
                    bestCloseDist = dist;
                    bestCloseSim = sim;
                    bestClose = c.fee();
                }
            }
        }
        return bestByName != null ? bestByName : bestClose;
    }

    /** 두 주차장 이름 유사도 (0.0 ~ 1.0) */
    static double nameSimilarity(String a, String b) {
        String na = normalize(a);
        String nb = normalize(b);
        if (na.isEmpty() || nb.isEmpty()) {
            return 0.0;
        }
        if (na.equals(nb)) {
            return 1.0;
        }
        String ca = coreName(a);
        String cb = coreName(b);
        if (ca.length() >= 2 && cb.length() >= 2) {
            if (ca.equals(cb)) {
                return 1.0;
            }
            if (ca.contains(cb) || cb.contains(ca)) {
                return 0.85;
            }
            return diceBigram(ca, cb);
        }
        if (na.contains(nb) || nb.contains(na)) {
            return 0.85;
        }
        return diceBigram(na, nb);
    }

    private static double diceBigram(String a, String b) {
        if (a.length() < 2 || b.length() < 2) {
            return a.equals(b) ? 1.0 : 0.0;
        }
        Map<String, Integer> counts = new HashMap<>();
        int totalA = a.length() - 1;
        for (int i = 0; i < totalA; i++) {
            counts.merge(a.substring(i, i + 2), 1, Integer::sum);
        }
        int totalB = b.length() - 1;
        int overlap = 0;
        for (int i = 0; i < totalB; i++) {
            String bg = b.substring(i, i + 2);
            int c = counts.getOrDefault(bg, 0);
            if (c > 0) {
                overlap++;
                counts.put(bg, c - 1);
            }
        }
        return (2.0 * overlap) / (totalA + totalB);
    }

    private static String normalize(String name) {
        if (name == null) {
            return "";
        }
        return name.toLowerCase(Locale.ROOT).replaceAll("[\\s\\p{Punct}]+", "");
    }

    private static String coreName(String name) {
        return normalize(name)
                .replace("공영주차장", "")
                .replace("민영주차장", "")
                .replace("부설주차장", "")
                .replace("노외주차장", "")
                .replace("노상주차장", "")
                .replace("주차장", "")
                .replace("공영", "")
                .replace("민영", "");
    }

    /** 두 위경도 사이 거리(m) */
    static double haversineMeters(double lat1, double lng1, double lat2, double lng2) {
        double r = 6_371_000.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double sinLat = Math.sin(dLat / 2);
        double sinLng = Math.sin(dLng / 2);
        double h = sinLat * sinLat + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * sinLng * sinLng;
        return 2 * r * Math.asin(Math.min(1.0, Math.sqrt(h)));
    }
}
