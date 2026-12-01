package com.ssafy.bu0305.ai.itinerary;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import com.ssafy.bu0305.ai.itinerary.CandidatePool.Candidate;

/**
 * 기본 후보를 고르게 뽑는다 (순수 로직). 인기(공개 계획에 담긴 횟수)가 있는 곳을 인기순으로 먼저, 나머지는 구군별로 섞어 구군을 돌아가며 하나씩 뽑는다.
 * 같은 seed 면 같은 결과라 테스트·재현이 된다.
 */
final class CandidatePicker {

    private static final int NO_GUGUN = -1;

    private CandidatePicker() {
    }

    static List<Candidate> pick(List<Candidate> all, int n, long seed) {
        if (all == null || all.isEmpty() || n <= 0) {
            return List.of();
        }
        List<Candidate> out = new ArrayList<>();
        all.stream().filter(c -> c.popularity() > 0)
                .sorted(Comparator.comparingInt(Candidate::popularity).reversed())
                .limit(n).forEach(out::add);
        if (out.size() >= n) {
            return List.copyOf(out);
        }

        // 구군 코드 순으로 묶어 두면 같은 입력은 항상 같은 순서가 된다
        Map<Integer, List<Candidate>> byGugun = new TreeMap<>();
        for (Candidate c : all) {
            if (c.popularity() > 0) {
                continue;
            }
            byGugun.computeIfAbsent(c.gugunCode() == null ? NO_GUGUN : c.gugunCode(), k -> new ArrayList<>()).add(c);
        }
        Random random = new Random(seed);
        List<List<Candidate>> groups = new ArrayList<>(byGugun.values());
        groups.forEach(g -> java.util.Collections.shuffle(g, random));

        for (int round = 0; out.size() < n; round++) {
            boolean any = false;
            for (List<Candidate> g : groups) {
                if (round < g.size() && out.size() < n) {
                    out.add(g.get(round));
                    any = true;
                }
            }
            if (!any) {
                break;
            }
        }
        return List.copyOf(out);
    }
}
