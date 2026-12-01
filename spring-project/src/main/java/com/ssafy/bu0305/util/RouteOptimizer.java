package com.ssafy.bu0305.util;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 한 블록 안 방문 순서 최적화 (열린 경로 : 출발지로 돌아오지 않는다).
 * <ul>
 * <li>fixed[i] 인 장소는 원래 자리 그대로 (블록 첫 장소·📌·좌표 없음)</li>
 * <li>time[i] 가 있는 고정되지 않은 장소끼리는 시각 순서를 지킨다</li>
 * <li>장소 12곳 이하는 비트마스크 DP(정확해), 그보다 많으면 원래 순서에서 시작해 자리 바꾸기로 개선</li>
 * </ul>
 */
public final class RouteOptimizer {

    public static final int EXACT_MAX = 12;
    private static final int INF = Integer.MAX_VALUE / 4;

    private RouteOptimizer() {
    }

    /** 결과 : 새 순서(원래 인덱스)와 정확해 여부 */
    public record Result(int[] order, boolean exact) {
    }

    public static Result optimize(int[][] cost, boolean[] fixed, Integer[] time) {
        int n = cost.length;
        if (n <= 2) {
            return new Result(identity(n), true);
        }
        return n <= EXACT_MAX ? new Result(exact(cost, fixed, time), true) : new Result(improve(cost, fixed, time), false);
    }

    public static int total(int[][] cost, int[] order) {
        int t = 0;
        for (int i = 1; i < order.length; i++) {
            t += cost[order[i - 1]][order[i]];
        }
        return t;
    }

    // ------------------------------------------------------------------ 정확해

    private static int[] exact(int[][] cost, boolean[] fixed, Integer[] time) {
        int n = cost.length;
        int full = (1 << n) - 1;
        int[] fixedAt = new int[n]; // 위치 p 에 고정된 장소 (없으면 -1)
        Arrays.fill(fixedAt, -1);
        for (int i = 0; i < n; i++) {
            if (fixed[i]) {
                fixedAt[i] = i;
            }
        }
        int[][] dp = new int[1 << n][n];
        int[][] parent = new int[1 << n][n];
        for (int[] row : dp) {
            Arrays.fill(row, INF);
        }
        for (int s = 0; s < n; s++) {
            if (canPlace(s, 0, 0, fixed, fixedAt, time)) {
                dp[1 << s][s] = 0;
            }
        }
        for (int mask = 1; mask <= full; mask++) {
            int p = Integer.bitCount(mask); // 다음에 채울 위치
            if (p >= n) {
                continue;
            }
            for (int last = 0; last < n; last++) {
                int base = dp[mask][last];
                if (base >= INF) {
                    continue;
                }
                for (int s = 0; s < n; s++) {
                    if ((mask & (1 << s)) != 0 || !canPlace(s, p, mask, fixed, fixedAt, time)) {
                        continue;
                    }
                    int nm = mask | (1 << s);
                    int v = base + cost[last][s];
                    if (v < dp[nm][s]) {
                        dp[nm][s] = v;
                        parent[nm][s] = last;
                    }
                }
            }
        }
        int best = -1;
        for (int last = 0; last < n; last++) {
            if (dp[full][last] < INF && (best < 0 || dp[full][last] < dp[full][best])) {
                best = last;
            }
        }
        if (best < 0) {
            return identity(n); // 제약이 서로 맞지 않으면 그대로
        }
        int[] order = new int[n];
        int mask = full;
        for (int p = n - 1; p >= 0; p--) {
            order[p] = best;
            int prev = parent[mask][best];
            mask &= ~(1 << best);
            best = prev;
        }
        return order;
    }

    /** 위치 p 에 장소 s 를 놓을 수 있는지 (고정 자리·시각 순서) */
    private static boolean canPlace(int s, int p, int mask, boolean[] fixed, int[] fixedAt, Integer[] time) {
        if (fixedAt[p] >= 0) {
            return s == fixedAt[p];
        }
        if (fixed[s]) {
            return false;
        }
        if (time[s] != null) { // 더 이른 시각의 (고정 안 된) 장소가 아직 안 놓였으면 안 된다
            for (int o = 0; o < time.length; o++) {
                if (o != s && !fixed[o] && time[o] != null && time[o] < time[s] && (mask & (1 << o)) == 0) {
                    return false;
                }
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ 휴리스틱

    private static int[] improve(int[][] cost, boolean[] fixed, Integer[] time) {
        int n = cost.length;
        int[] order = identity(n);
        List<Integer> free = new ArrayList<>();
        for (int p = 0; p < n; p++) {
            if (!fixed[p]) {
                free.add(p);
            }
        }
        boolean better = true;
        for (int round = 0; better && round < 50; round++) {
            better = false;
            for (int a = 0; a < free.size(); a++) {
                for (int b = a + 1; b < free.size(); b++) {
                    int i = free.get(a);
                    int j = free.get(b);
                    int before = total(cost, order);
                    swap(order, i, j);
                    if (timeOrdered(order, fixed, time) && total(cost, order) < before) {
                        better = true;
                    } else {
                        swap(order, i, j);
                    }
                }
            }
        }
        return order;
    }

    private static boolean timeOrdered(int[] order, boolean[] fixed, Integer[] time) {
        Integer prev = null;
        for (int s : order) {
            if (!fixed[s] && time[s] != null) {
                if (prev != null && time[s] < prev) {
                    return false;
                }
                prev = time[s];
            }
        }
        return true;
    }

    private static void swap(int[] a, int i, int j) {
        int t = a[i];
        a[i] = a[j];
        a[j] = t;
    }

    private static int[] identity(int n) {
        int[] o = new int[n];
        for (int i = 0; i < n; i++) {
            o[i] = i;
        }
        return o;
    }
}
