package com.ssafy.bu0305.batch.tasklet;

import java.time.LocalDate;
import java.util.List;
import java.util.TreeMap;
import java.util.stream.Collectors;

import org.springframework.batch.core.step.StepExecution;
import org.springframework.batch.infrastructure.item.ExecutionContext;

import com.ssafy.bu0305.batch.dao.BriefingMapper;
import com.ssafy.bu0305.batch.domain.BriefingArticle;
import com.ssafy.bu0305.batch.domain.BriefingRegion;
import com.ssafy.bu0305.batch.domain.DailyBriefing;

public final class BriefingContext {

    public static final String ID = "briefing.id";
    public static final String FETCHED = "briefing.fetchedCount";
    public static final String REGIONS = "briefing.regionCodes";
    public static final String ARTICLES = "briefing.articleCount";
    public static final String AI = "briefing.aiCount";
    public static final String FALLBACK = "briefing.fallbackCount";
    public static final String REPORT_DATE = "reportDate";
    public static final String CUTOFF = "cutoffKst";

    private BriefingContext() { }

    static DailyBriefing collected(BriefingMapper mapper, StepExecution step) {
        var header = mapper.findByDate(LocalDate.parse(step.getJobParameters().getString(REPORT_DATE)));
        require(header != null && header.collectedAt() != null
                && header.jobInstanceId() == step.getJobExecution().getJobInstanceId());
        var context = step.getJobExecution().getExecutionContext();
        check(context, ID, header.briefingId());
        check(context, FETCHED, header.fetchedCount());
        return header;
    }

    static Prepared prepared(BriefingMapper mapper, StepExecution step) {
        var header = collected(mapper, step);
        var regions = mapper.findRegions(header.briefingId());
        var ranked = mapper.findRanked(header.briefingId());
        require(ranked.size() == header.articleCount());
        var groups = ranked.stream().collect(Collectors.groupingBy(BriefingArticle::regionCode,
                TreeMap::new, Collectors.toList()));
        require(regions.size() == groups.size());
        for (var region : regions) {
            var rows = groups.getOrDefault(region.regionCode(), List.of());
            require(region.articleCount() > 0 && rows.size() == region.articleCount());
            for (int i = 0; i < rows.size(); i++) {
                require(rows.get(i).rankNo() == i + 1);
            }
        }
        var context = step.getJobExecution().getExecutionContext();
        check(context, REGIONS, codes(regions));
        check(context, ARTICLES, ranked.size());
        return new Prepared(header, regions, groups);
    }

    static String codes(List<BriefingRegion> regions) {
        return regions.stream().map(BriefingRegion::regionCode).sorted().map(String::valueOf)
                .collect(Collectors.joining(","));
    }

    static Counts finalCounts(List<BriefingRegion> regions) {
        int ai = (int) regions.stream().filter(region -> region.summaryMode() == BriefingRegion.Mode.AI).count();
        int fallback = (int) regions.stream().filter(region -> region.summaryMode() == BriefingRegion.Mode.FALLBACK).count();
        require(ai + fallback == regions.size());
        return new Counts(ai, fallback);
    }

    static void check(ExecutionContext context, String key, Object expected) {
        if (context.containsKey(key)) {
            require(expected.equals(context.get(key)));
        } else {
            context.put(key, expected);
        }
    }

    static void require(boolean valid) {
        if (!valid) {
            throw new IllegalStateException("BRIEFING_DATA_INCONSISTENT");
        }
    }

    record Counts(int ai, int fallback) { }

    record Prepared(DailyBriefing header, List<BriefingRegion> regions,
                    TreeMap<Integer, List<BriefingArticle>> articlesByRegion) { }
}
