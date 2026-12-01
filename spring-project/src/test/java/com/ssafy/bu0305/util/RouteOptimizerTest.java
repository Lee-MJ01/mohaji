package com.ssafy.bu0305.util;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

class RouteOptimizerTest {

    /** 완전탐색으로 구한 최소 비용 (제약 포함) */
    private int brute(int[][] cost, boolean[] fixed, Integer[] time) {
        int n = cost.length;
        int[] best = { Integer.MAX_VALUE };
        permute(new int[n], new boolean[n], 0, cost, fixed, time, best);
        return best[0];
    }

    private void permute(int[] cur, boolean[] used, int p, int[][] cost, boolean[] fixed, Integer[] time, int[] best) {
        int n = cost.length;
        if (p == n) {
            Integer prev = null;
            for (int s : cur) {
                if (!fixed[s] && time[s] != null) {
                    if (prev != null && time[s] < prev) {
                        return;
                    }
                    prev = time[s];
                }
            }
            best[0] = Math.min(best[0], RouteOptimizer.total(cost, cur));
            return;
        }
        for (int s = 0; s < n; s++) {
            if (used[s] || (fixed[p] && s != p) || (!fixed[p] && fixed[s])) {
                continue;
            }
            used[s] = true;
            cur[p] = s;
            permute(cur, used, p + 1, cost, fixed, time, best);
            used[s] = false;
        }
    }

    private int[][] randomCost(Random rnd, int n) {
        int[][] c = new int[n][n];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                c[i][j] = i == j ? 0 : 1 + rnd.nextInt(60);
            }
        }
        return c;
    }

    @Test
    void 정확해는_완전탐색과_같은_비용이고_제약을_지킨다() {
        Random rnd = new Random(42);
        for (int round = 0; round < 60; round++) {
            int n = 3 + rnd.nextInt(5); // 3~7곳
            int[][] cost = randomCost(rnd, n);
            boolean[] fixed = new boolean[n];
            Integer[] time = new Integer[n];
            fixed[0] = true;
            for (int i = 1; i < n; i++) {
                fixed[i] = rnd.nextInt(5) == 0;
                time[i] = rnd.nextInt(4) == 0 ? rnd.nextInt(600) : null;
            }
            RouteOptimizer.Result r = RouteOptimizer.optimize(cost, fixed, time);

            assertTrue(r.exact());
            assertEquals(brute(cost, fixed, time), RouteOptimizer.total(cost, r.order()), "round " + round);
            for (int i = 0; i < n; i++) {
                if (fixed[i]) {
                    assertEquals(i, r.order()[i], "고정 장소는 제자리");
                }
            }
        }
    }

    @Test
    void 일직선_위_장소는_가까운_순서로_줄을_세운다() {
        // 위치 0, 3, 1, 2 (1차원) → 0, 1, 2, 3 순서가 최소
        int[] x = { 0, 3, 1, 2 };
        int[][] cost = new int[4][4];
        for (int i = 0; i < 4; i++) {
            for (int j = 0; j < 4; j++) {
                cost[i][j] = Math.abs(x[i] - x[j]) * 10;
            }
        }
        RouteOptimizer.Result r = RouteOptimizer.optimize(cost, new boolean[] { true, false, false, false }, new Integer[4]);
        assertArrayEquals(new int[] { 0, 2, 3, 1 }, r.order());
    }

    @Test
    void 장소가_많으면_휴리스틱으로_개선하고_고정_자리는_지킨다() {
        Random rnd = new Random(7);
        int n = 20;
        int[][] cost = randomCost(rnd, n);
        boolean[] fixed = new boolean[n];
        fixed[0] = true;
        fixed[10] = true;
        int[] identity = new int[n];
        for (int i = 0; i < n; i++) {
            identity[i] = i;
        }
        RouteOptimizer.Result r = RouteOptimizer.optimize(cost, fixed, new Integer[n]);

        assertEquals(false, r.exact());
        assertTrue(RouteOptimizer.total(cost, r.order()) <= RouteOptimizer.total(cost, identity));
        assertEquals(0, r.order()[0]);
        assertEquals(10, r.order()[10]);
    }
}
