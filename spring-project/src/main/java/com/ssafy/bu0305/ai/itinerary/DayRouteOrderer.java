package com.ssafy.bu0305.ai.itinerary;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

import com.ssafy.bu0305.ai.itinerary.CandidatePool.Candidate;
import com.ssafy.bu0305.util.GeoUtil;
import com.ssafy.bu0305.util.RouteOptimizer;

/**
 * 하루 안 방문 순서 정리 (직선거리 기준, 외부 API 없음). 음식점(유형 39)과 좌표 없는 장소는 제자리에 고정하고
 * 나머지만 재배치한다. 순서가 바뀌면 그날 원래 시각들을 시각 순으로 새 위치에 다시 붙이고 seq 를 다시 매긴다.
 */
public final class DayRouteOrderer {

    private static final int RESTAURANT = 39;
    private static final int LODGING = 32;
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
        List<ItineraryDraft.Item> orig = day.items();
        int n = orig == null ? 0 : orig.size();
        if (n < 2) {
            return day;
        }
        // 숙소(유형 32)가 있으면 마지막 하나를 맨 뒤로 옮기고 고정한다
        int lodging = -1;
        for (int i = 0; i < n; i++) {
            Candidate c = byNo.get(orig.get(i).attractionNo());
            if (c != null && c.contentTypeId() == LODGING) {
                lodging = i;
            }
        }
        boolean hasFixedTime = orig.stream().anyMatch(ItineraryDraft.Item::fixedTime);
        if (lodging >= 0 && orig.get(lodging).fixedTime()) {
            lodging = -1;
        }
        int[] base = new int[n]; // base[p] = 원래 위치
        int k = 0;
        for (int i = 0; i < n; i++) {
            if (i != lodging) {
                base[k++] = i;
            }
        }
        if (lodging >= 0) {
            base[k] = lodging;
        }
        List<ItineraryDraft.Item> items = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            items.add(orig.get(base[i]));
        }
        int[] order = new int[n]; // order[p] = items 안 위치
        for (int i = 0; i < n; i++) {
            order[i] = i;
        }
        if (n >= MIN_ITEMS && !hasFixedTime) {
            boolean[] fixed = new boolean[n];
            Candidate[] cs = new Candidate[n];
            for (int i = 0; i < n; i++) {
                ItineraryDraft.Item it = items.get(i);
                cs[i] = byNo.get(it.attractionNo());
                fixed[i] = cs[i] == null || cs[i].contentTypeId() == RESTAURANT
                        || (lodging >= 0 && i == n - 1);
            }
            fixed[0] = true;
            int[][] cost = new int[n][n];
            for (int i = 0; i < n; i++) {
                for (int j = 0; j < n; j++) {
                    if (i != j && cs[i] != null && cs[j] != null) {
                        cost[i][j] = (int) Math.round(
                                GeoUtil.km(cs[i].lat(), cs[i].lng(), cs[j].lat(), cs[j].lng()) * 1000);
                    }
                }
            }
            int[] opt = RouteOptimizer.optimize(cost, fixed, new Integer[n]).order();
            if (RouteOptimizer.total(cost, opt) < RouteOptimizer.total(cost, order)) {
                order = opt; // 나아질 때만 쓴다
            }
        }
        int[] fin = new int[n]; // fin[p] = 원래 위치
        boolean same = true;
        for (int p = 0; p < n; p++) {
            fin[p] = base[order[p]];
            same &= fin[p] == p;
        }
        if (same) {
            return day;
        }
        String[] times = hasFixedTime ? null : sortedTimes(orig);
        List<ItineraryDraft.Item> moved = new ArrayList<>();
        for (int p = 0; p < n; p++) {
            ItineraryDraft.Item it = orig.get(fin[p]);
            Candidate place = byNo.get(it.attractionNo());
            String time = times == null || place == null || place.contentTypeId() == RESTAURANT
                    ? it.time() : times[p];
            moved.add(it.scheduled(p + 1, time));
        }
        return new ItineraryDraft.Day(day.dayNo(), day.date(), day.weather(), moved);
    }

    /**
     * 실제 식당·보충 장소·숙소가 결정된 뒤 다시 최적화한다.
     * 전날 숙소가 없으면 첫 방문지는 출발점이다. 숙소, 식사, 고정 시각은 제자리에 둔다.
     */
    static List<ItineraryDraft.Item> improveFinal(List<ItineraryDraft.Item> items, Map<Integer, Candidate> byNo,
            Candidate departure, Function<List<ItineraryDraft.Item>, List<ItineraryDraft.Item>> reschedule) {
        if (items.size() < 2) {
            return items;
        }
        List<Candidate> stops = new ArrayList<>();
        if (departure != null) {
            stops.add(departure);
        }
        items.forEach(item -> stops.add(byNo.get(item.attractionNo())));
        if (stops.stream().anyMatch(c -> c == null || !Double.isFinite(c.lat()) || !Double.isFinite(c.lng()))) {
            return items;
        }
        int offset = departure == null ? 0 : 1;
        int n = stops.size();
        boolean[] fixed = new boolean[n];
        fixed[0] = true;
        for (int i = offset; i < n; i++) {
            fixed[i] |= isTimeAnchor(items.get(i - offset), stops.get(i));
        }

        // 총 직선거리를 우선하고, 미터 단위 동률이면 출발점 쪽으로 돌아가는 구간이 적은 순서를 택한다.
        double[] fromStart = stops.stream().mapToDouble(c -> km(stops.getFirst(), c)).toArray();
        int[][] cost = new int[n][n];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                int inward = fromStart[i] - fromStart[j] >= 0.1 ? 1 : 0;
                cost[i][j] = (int) Math.round(km(stops.get(i), stops.get(j)) * 1000) * n + inward;
            }
        }
        int[] original = IntStream.range(0, n).toArray();
        int before = RouteOptimizer.total(cost, original);
        int[] shortest = RouteOptimizer.optimize(cost, fixed, new Integer[n]).order();
        if (RouteOptimizer.total(cost, shortest) >= before) {
            return items;
        }
        List<ItineraryDraft.Item> scheduled = reschedule.apply(reorder(items, shortest, offset));
        if (scheduled != null) {
            return scheduled;
        }

        // 거리 최적해가 시각을 맞추지 못하면 실행 가능한 단일 교환 중 가장 짧은 것을 고른다.
        List<ItineraryDraft.Item> best = items;
        int bestCost = before;
        for (int i = 0; i < n; i++) {
            if (fixed[i]) {
                continue;
            }
            for (int j = i + 1; j < n; j++) {
                if (fixed[j]) {
                    continue;
                }
                int[] swapped = original.clone();
                swapped[i] = j;
                swapped[j] = i;
                int candidateCost = RouteOptimizer.total(cost, swapped);
                if (candidateCost < bestCost) {
                    scheduled = reschedule.apply(reorder(items, swapped, offset));
                    if (scheduled != null) {
                        best = scheduled;
                        bestCost = candidateCost;
                    }
                }
            }
        }
        return best;
    }

    static boolean isTimeAnchor(ItineraryDraft.Item item, Candidate place) {
        return item.fixedTime() || place.contentTypeId() == RESTAURANT || place.contentTypeId() == LODGING;
    }

    private static List<ItineraryDraft.Item> reorder(List<ItineraryDraft.Item> items, int[] order, int offset) {
        return Arrays.stream(order, offset, order.length).mapToObj(i -> items.get(i - offset)).toList();
    }

    private static double km(Candidate a, Candidate b) {
        return GeoUtil.km(a.lat(), a.lng(), b.lat(), b.lng());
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
