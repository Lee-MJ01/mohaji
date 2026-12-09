package com.ssafy.bu0305.taste;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 여러 사람의 취향을 합친다 (DB 없이 계산만).
 * 축마다 평균·폭(가장 큰 점수 - 가장 작은 점수)을 보고
 *   SPLIT : 두 명 이상이고 폭이 SPLIT_GAP 이상 (한쪽 끝과 반대쪽 끝에 사람이 있음)
 *   AGREE : 평균이 한쪽으로 LEAN 이상
 *   MIXED : 그 밖 (반반)
 */
public final class GroupTaste {

    static final int SPLIT_GAP = 150;
    static final int LEAN = 50;

    /** 의견이 갈리는 축마다 같이 만족하는 방법 */
    static final Map<TasteAxis, String> TIPS = Map.of(
            TasteAxis.PACE, "오전엔 부지런히 돌고, 오후엔 카페에서 쉬어 가요.",
            TasteAxis.ACTIVE, "액티비티 하는 날과 푹 쉬는 날을 번갈아 넣어요.",
            TasteAxis.NATURE, "낮에는 자연, 밤에는 도시 야경으로 나눠요.",
            TasteAxis.FOOD, "끼니마다 맛집 한 곳씩만 확실하게 골라요.",
            TasteAxis.CULTURE, "역사 명소 근처의 요즘 카페를 함께 넣어요.",
            TasteAxis.BUDGET, "숙소는 가성비로, 특별한 체험 한 번은 아낌없이.");

    public record Axis(String key, String left, String right, int mean, int min, int max, String state, String text) {
    }

    public record Result(int count, String typeName, List<String> tags,
            @com.fasterxml.jackson.annotation.JsonIgnore Map<TasteAxis, Integer> means,
            List<Axis> axes, List<String> tips, String perDay) {
    }

    private GroupTaste() {
    }

    public static Result of(List<Map<TasteAxis, Integer>> people) {
        Map<TasteAxis, Integer> means = new EnumMap<>(TasteAxis.class);
        List<Axis> axes = new ArrayList<>();
        List<String> tips = new ArrayList<>();
        int n = people.size();
        for (TasteAxis axis : TasteAxis.values()) {
            int sum = 0, min = 100, max = -100;
            for (Map<TasteAxis, Integer> p : people) {
                int v = p.getOrDefault(axis, 0);
                sum += v;
                min = Math.min(min, v);
                max = Math.max(max, v);
            }
            int mean = n == 0 ? 0 : Math.round((float) sum / n);
            if (n == 0) {
                min = max = 0;
            }
            means.put(axis, mean);
            String state;
            String text;
            if (n >= 2 && max - min >= SPLIT_GAP) {
                state = "SPLIT";
                // 화면에서 앞에 "갈려요" 를 이미 붙여 보여 주므로 여기서는 양쪽만 적는다 (문구 중복 방지)
                text = axis.left() + " vs " + axis.right();
                tips.add(TIPS.get(axis));
            } else if (Math.abs(mean) >= LEAN) {
                state = "AGREE";
                text = (n >= 2 ? "다 같이 " : "") + (mean > 0 ? axis.right() : axis.left());
            } else {
                state = "MIXED";
                text = "반반";
            }
            axes.add(new Axis(axis.key(), axis.left(), axis.right(), mean, min, max, state, text));
        }
        int pace = means.get(TasteAxis.PACE);
        String perDay = pace <= -LEAN ? "하루 3~4곳이면 충분해요." : pace >= LEAN ? "하루 6곳 넘게 돌아도 좋아요." : "하루 4~5곳이 알맞아요.";
        String typeName = n == 0 ? null : TasteScorer.typeName(means);
        // 모두가 정반대라 평균이 0 에 모이면 "무엇이든 좋은" 이 아니라 의견이 크게 갈린다고 알려 준다
        boolean anySplit = axes.stream().anyMatch(a -> "SPLIT".equals(a.state()));
        if (n >= 2 && anySplit && TasteScorer.strongest(means).isEmpty()) {
            typeName = "취향이 달라서 더 재밌는 팀";
        }
        return new Result(n, typeName, n == 0 ? List.of() : TasteScorer.tags(means),
                means, axes, tips, perDay);
    }

    /** 관광지 점수 : 축마다 (평균/100 × 장소 특징)의 합 */
    public static double match(Map<TasteAxis, Integer> means, Map<TasteAxis, Integer> features) {
        double s = 0;
        for (var e : features.entrySet()) {
            s += means.getOrDefault(e.getKey(), 0) / 100.0 * e.getValue();
        }
        return s;
    }

    /** 왜 추천했는지 : 평균이 LEAN 이상인 축 중 장소가 같은 쪽인 것 ("#자연") */
    public static List<String> reasons(Map<TasteAxis, Integer> means, Map<TasteAxis, Integer> features) {
        List<String> out = new ArrayList<>();
        for (var e : features.entrySet()) {
            int m = means.getOrDefault(e.getKey(), 0);
            if (Math.abs(m) >= LEAN && Integer.signum(m) == Integer.signum(e.getValue())) {
                out.add("#" + (m > 0 ? e.getKey().right() : e.getKey().left()));
            }
        }
        return out;
    }

    /** JSON 용 : 축 키로 */
    public static Map<String, Integer> keyed(Map<TasteAxis, Integer> m) {
        Map<String, Integer> out = new LinkedHashMap<>();
        m.forEach((k, v) -> out.put(k.key(), v));
        return out;
    }
}
