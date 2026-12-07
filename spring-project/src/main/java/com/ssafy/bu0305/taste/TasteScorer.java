package com.ssafy.bu0305.taste;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import com.ssafy.bu0305.exception.ApiException;

/** 답 문자열("AB-…") → 축 점수 → 유형 이름 (DB 없이 계산만) */
public final class TasteScorer {

    /** 몇 문제 이상 골라야 결과를 낼지 ("상관없어요"만 누르면 의미가 없다) */
    static final int MIN_PICKED = 6;

    private TasteScorer() {
    }

    /** 답 검사 : 질문 수와 같은 길이, A·B·- 만, 고른 답 MIN_PICKED 개 이상 */
    public static String clean(String answers) {
        String a = answers == null ? "" : answers.trim().toUpperCase();
        if (a.length() != TasteQuestions.ALL.size() || !a.matches("[AB-]+")) {
            throw ApiException.badRequest("모든 질문에 답해 주세요.");
        }
        if (a.chars().filter(c -> c != '-').count() < MIN_PICKED) {
            throw ApiException.badRequest("적어도 " + MIN_PICKED + "개는 골라 주세요.");
        }
        return a;
    }

    /** 축마다 -100 ~ 100 */
    public static Map<TasteAxis, Integer> score(String answers) {
        Map<TasteAxis, Integer> sum = new EnumMap<>(TasteAxis.class);
        for (TasteAxis axis : TasteAxis.values()) {
            sum.put(axis, 0);
        }
        for (TasteQuestions.Question q : TasteQuestions.ALL) {
            char c = answers.charAt(q.no() - 1);
            if (c == '-') {
                continue;
            }
            boolean right = (c == 'A') == q.aRight();
            sum.merge(q.axis(), right ? 1 : -1, Integer::sum);
        }
        Map<TasteAxis, Integer> out = new EnumMap<>(TasteAxis.class);
        sum.forEach((axis, s) -> out.put(axis, Math.round(100f * s / TasteQuestions.PER_AXIS.get(axis))));
        return out;
    }

    /** 점수가 0 이 아닌 축을 센 순서로 (같으면 축 순서) */
    static List<TasteAxis> strongest(Map<TasteAxis, Integer> scores) {
        List<TasteAxis> axes = new ArrayList<>();
        for (TasteAxis axis : TasteAxis.values()) {
            if (scores.getOrDefault(axis, 0) != 0) {
                axes.add(axis);
            }
        }
        axes.sort(Comparator.comparingInt((TasteAxis a) -> -Math.abs(scores.get(a))));
        return axes;
    }

    /** "느긋한 자연파" : 가장 센 축의 형용사 + 두 번째 축의 이름. 축이 하나면 "느긋한 여행자" */
    public static String typeName(Map<TasteAxis, Integer> scores) {
        List<TasteAxis> top = strongest(scores);
        if (top.isEmpty()) {
            return "무엇이든 좋은 여행자";
        }
        String adj = top.get(0).side(scores.get(top.get(0))).adj();
        if (top.size() == 1) {
            return adj + " 여행자";
        }
        return adj + " " + top.get(1).side(scores.get(top.get(1))).noun();
    }

    /** 해시태그 : 센 순서로 최대 3개 ("#여유", "#자연" …) */
    public static List<String> tags(Map<TasteAxis, Integer> scores) {
        return strongest(scores).stream().limit(3)
                .map(a -> "#" + (scores.get(a) > 0 ? a.right() : a.left()))
                .toList();
    }
}
