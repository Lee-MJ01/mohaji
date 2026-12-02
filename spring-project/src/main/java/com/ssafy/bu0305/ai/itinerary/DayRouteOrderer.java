package com.ssafy.bu0305.ai.itinerary;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import com.ssafy.bu0305.ai.itinerary.CandidatePool.Candidate;
import com.ssafy.bu0305.util.GeoUtil;
import com.ssafy.bu0305.util.RouteOptimizer;

/**
 * 하루 안 방문 순서 정리 (직선거리 기준, 외부 API 없음). 음식점(유형 39)과 좌표 없는 장소는 제자리에 고정하고
 * 나머지만 재배치한다. 순서가 바뀌면 그날 원래 시각들을 시각 순으로 새 위치에 다시 붙이고 seq 를 다시 매긴다.
 */
public final class DayRouteOrderer {

    private static final int RESTAURANT = 39;
    private static final int MIN_ITEMS = 4; // 3곳 이하는 그대로
    private static final Pattern HHMM = Pattern.compile("([01][0-9]|2[0-3]):[0-5][0-9]");

    private DayRouteOrderer() {
    }

    public static List<ItineraryDraft.Day> order(List<ItineraryDraft.Day> days, CandidatePool pool) {
        if (days == null || pool == null || pool.attractions() == null) {
            return days;
        }
        Map<Integer, Candidate> byNo = new HashMap<>();
        for (Candidate c : pool.attractions()) {
            byNo.put(c.attractionNo(), c);
        }
        List<ItineraryDraft.Day> out = new ArrayList<>();
        for (ItineraryDraft.Day d : days) {
            out.add(orderDay(d, byNo));
        }
        return out;
    }

    private static ItineraryDraft.Day orderDay(ItineraryDraft.Day day, Map<Integer, Candidate> byNo) {
        List<ItineraryDraft.Item> items = day.items();
        int n = items == null ? 0 : items.size();
        if (n < MIN_ITEMS) {
            return day;
        }
        boolean[] fixed = new boolean[n];
        Candidate[] cs = new Candidate[n];
        for (int i = 0; i < n; i++) {
            ItineraryDraft.Item it = items.get(i);
            cs[i] = byNo.get(it.attractionNo());
            fixed[i] = cs[i] == null || cs[i].contentTypeId() == RESTAURANT;
        }
        int[][] cost = new int[n][n];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                if (i != j && cs[i] != null && cs[j] != null) {
                    cost[i][j] = (int) Math.round(GeoUtil.km(cs[i].lat(), cs[i].lng(), cs[j].lat(), cs[j].lng()) * 1000);
                }
            }
        }
        int[] order = RouteOptimizer.optimize(cost, fixed, new Integer[n]).order();
        int[] identity = new int[n];
        for (int i = 0; i < n; i++) {
            identity[i] = i;
        }
        if (Arrays.equals(order, identity) || RouteOptimizer.total(cost, order) >= RouteOptimizer.total(cost, identity)) {
            return day; // 나아지지 않으면 그대로
        }
        String[] times = sortedTimes(items);
        List<ItineraryDraft.Item> moved = new ArrayList<>();
        for (int p = 0; p < n; p++) {
            ItineraryDraft.Item it = items.get(order[p]);
            moved.add(new ItineraryDraft.Item(p + 1, it.attractionNo(), it.name(), it.contentType(),
                    times == null ? it.time() : times[p], it.stayMin(), it.reason(), it.indoorAlt()));
        }
        return new ItineraryDraft.Day(day.dayNo(), day.date(), day.weather(), moved);
    }

    /** 원래 시각을 시각 순으로 정렬한 배열. HH:mm 이 아닌 값이 있으면 null */
    private static String[] sortedTimes(List<ItineraryDraft.Item> items) {
        String[] t = new String[items.size()];
        for (int i = 0; i < t.length; i++) {
            String s = items.get(i).time();
            if (s == null || !HHMM.matcher(s).matches()) {
                return null;
            }
            t[i] = s;
        }
        Arrays.sort(t);
        return t;
    }
}
