package com.ssafy.bu0305.model.service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.ssafy.bu0305.model.mapper.RegionInterestMapper;
import com.ssafy.bu0305.model.mapper.RegionInterestMapper.Totals;
import com.ssafy.bu0305.util.TtlCache;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class PopularRegionServiceImpl implements PopularRegionService {
    private record Window(int days, int limit) {
    }

    private record Visit(String viewerKey, int sidoCode, String source) {
    }

    private record Sido(int code, String name) {
    }

    private static final List<Sido> DEFAULT_SIDOS = List.of(
            new Sido(1, "서울"), new Sido(6, "부산"), new Sido(39, "제주"),
            new Sido(32, "강원"), new Sido(35, "경북"), new Sido(38, "전남"));
    private static final Counts ZERO = new Counts(0, 0, 0, 0);

    private final RegionInterestMapper mapper;
    private final TransactionTemplate afterPlanCommit;
    private final TtlCache<Visit, Boolean> visits = new TtlCache<>(Duration.ofMinutes(30), 50_000);
    private final TtlCache<Window, List<Region>> results = new TtlCache<>(Duration.ofMinutes(5), 840);

    public PopularRegionServiceImpl(RegionInterestMapper mapper, PlatformTransactionManager transactionManager) {
        this.mapper = mapper;
        afterPlanCommit = new TransactionTemplate(transactionManager);
        afterPlanCommit.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    public void record(Integer sidoCode, Integer gugunCode, String source, String viewerKey) {
        if (sidoCode == null) {
            return;
        }
        try {
            if (SEARCH.equals(source) || VIEW.equals(source)) {
                if (viewerKey == null || !visits.putIfAbsent(new Visit(viewerKey, sidoCode, source), true)) {
                    return;
                }
            }
            if (PLAN.equals(source) && TransactionSynchronizationManager.isActualTransactionActive()) {
                // 저장이 확정된 뒤 별도 트랜잭션에서 실행해 집계 실패가 계획 저장에 번지지 않게 한다.
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        try {
                            afterPlanCommit.executeWithoutResult(tx -> mapper.insert(sidoCode, gugunCode, source));
                        } catch (RuntimeException e) {
                            logRecordFailure(source, e);
                        }
                    }
                });
            } else {
                mapper.insert(sidoCode, gugunCode, source);
            }
        } catch (RuntimeException e) {
            logRecordFailure(source, e);
        }
    }

    private static void logRecordFailure(String source, RuntimeException e) {
        log.warn("지역 관심 기록 실패 ({}): {}", source, e.getClass().getSimpleName());
    }

    @Override
    public List<Region> popular(int days, int limit) {
        Window window = new Window(Math.clamp(days, 7, 90), Math.clamp(limit, 3, 12));
        return results.get(window, () -> rank(mapper.selectTotals(window.days()), window.limit()));
    }

    private static List<Region> rank(List<Totals> rows, int limit) {
        List<Totals> sorted = rows.stream()
                .filter(row -> row.counts().weightedTotal() > 0)
                .sorted(Comparator.<Totals>comparingLong(row -> row.counts().weightedTotal()).reversed()
                        .thenComparingInt(Totals::sidoCode))
                .limit(limit)
                .toList();
        List<Region> result = new ArrayList<>();
        long top = sorted.isEmpty() ? 1 : sorted.getFirst().counts().weightedTotal();
        for (Totals row : sorted) {
            Counts counts = row.counts();
            long total = counts.weightedTotal();
            result.add(new Region(row.sidoCode(), row.name(), result.size() + 1, (int) Math.round(100.0 * total / top),
                    total, counts, false));
        }
        for (Sido sido : DEFAULT_SIDOS) {
            if (result.size() == limit) {
                break;
            }
            if (result.stream().noneMatch(region -> region.sidoCode() == sido.code())) {
                result.add(new Region(sido.code(), sido.name(), result.size() + 1, 0, 0, ZERO, true));
            }
        }
        return List.copyOf(result);
    }

    @Scheduled(cron = "0 30 4 * * *", zone = "Asia/Seoul")
    public void purgeExpired() {
        mapper.deleteExpired();
    }
}
