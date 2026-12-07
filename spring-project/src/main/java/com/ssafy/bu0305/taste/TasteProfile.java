package com.ssafy.bu0305.taste;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 취향 결과. scores 의 키는 pace·active·nature·food·culture·budget (-100 ~ 100).
 * answers 는 본인에게만 내려간다 (다시 하기 화면에서 고른 답 표시).
 */
public record TasteProfile(String userId, String typeName, List<String> tags, Map<String, Integer> scores,
        String answers, LocalDateTime updatedAt) {

    public static TasteProfile of(TasteRow row, boolean withAnswers) {
        Map<TasteAxis, Integer> s = row.scores();
        Map<String, Integer> keyed = new LinkedHashMap<>();
        s.forEach((axis, v) -> keyed.put(axis.key(), v));
        return new TasteProfile(row.getUserId(), TasteScorer.typeName(s), TasteScorer.tags(s), keyed,
                withAnswers ? row.getAnswers() : null, row.getUpdatedAt());
    }
}
