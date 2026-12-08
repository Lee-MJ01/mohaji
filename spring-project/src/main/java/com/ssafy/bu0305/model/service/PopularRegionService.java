package com.ssafy.bu0305.model.service;

import java.util.List;

public interface PopularRegionService {
    String PLAN = "PLAN";
    String AI = "AI";
    String SEARCH = "SEARCH";
    String VIEW = "VIEW";

    record Counts(long plan, long ai, long search, long view) {
        long weightedTotal() {
            return 3 * plan + 3 * ai + search + view;
        }
    }

    record Region(int sidoCode, String name, int rank, int score, long total, Counts counts, boolean sample) {
    }

    void record(Integer sidoCode, Integer gugunCode, String source, String viewerKey);

    List<Region> popular(int days, int limit);
}
