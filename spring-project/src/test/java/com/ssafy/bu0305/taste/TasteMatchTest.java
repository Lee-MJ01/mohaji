package com.ssafy.bu0305.taste;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class TasteMatchTest {

    private static TasteProfile profile(String userId, String typeName, List<String> tags, int pace, int active,
            int nature, int food, int culture, int budget) {
        Map<String, Integer> scores = new LinkedHashMap<>();
        scores.put("pace", pace);
        scores.put("active", active);
        scores.put("nature", nature);
        scores.put("food", food);
        scores.put("culture", culture);
        scores.put("budget", budget);
        return new TasteProfile(userId, typeName, tags, scores, null, null);
    }

    @Test
    void fewerThanTwoTypedMembers_returnsInsufficientInfo() {
        TasteMatch.Result r = TasteMatch.analyze(List.of(
                new TasteMatch.MemberInput("u1", "민준",
                        profile("u1", "느긋한 자연파", List.of("#여유"), -50, -50, 50, 0, 0, 0)),
                new TasteMatch.MemberInput("u2", "지수", null)));

        assertNull(r.overall().score());
        assertEquals("정보 부족", r.overall().level());
        assertThat(r.pairs()).isEmpty();
        assertThat(r.conflicts()).isEmpty();
        assertThat(r.agreements()).isEmpty();
        assertThat(r.members()).hasSize(2);
        assertNull(r.members().get(1).typeName());
    }

    @Test
    void identicalProfiles_score100AndPerfectLevel() {
        TasteProfile p1 = profile("u1", "느긋한 먹방파", List.of("#여유", "#먹방"), -80, -40, 20, 90, 0, -20);
        TasteProfile p2 = profile("u2", "느긋한 먹방파", List.of("#여유", "#먹방"), -80, -40, 20, 90, 0, -20);

        TasteMatch.Result r = TasteMatch.analyze(List.of(
                new TasteMatch.MemberInput("u1", "민준", p1),
                new TasteMatch.MemberInput("u2", "지수", p2)));

        assertEquals(100, r.overall().score());
        assertEquals("찰떡", r.overall().level());
        assertThat(r.pairs()).containsExactly(new TasteMatch.Pair("민준", "지수", 100));
        assertThat(r.conflicts()).isEmpty();
        assertThat(r.agreements()).hasSize(2);
        assertThat(r.tips()).isNotEmpty();
    }

    @Test
    void oppositePace_detectedAsConflict_andExactSimilarityMath() {
        // pace 차이 200 (유사도 0), 나머지 5축 차이 0 (유사도 100) → 평균 = 500/6 = 83.33 → 83점
        TasteProfile p1 = profile("u1", "느긋한 먹방파", List.of("#여유", "#먹방"), -100, 0, 0, 80, 0, 0);
        TasteProfile p2 = profile("u2", "부지런한 먹방파", List.of("#빡빡", "#먹방"), 100, 0, 0, 80, 0, 0);

        TasteMatch.Result r = TasteMatch.analyze(List.of(
                new TasteMatch.MemberInput("u1", "민준", p1),
                new TasteMatch.MemberInput("u2", "지수", p2)));

        assertEquals(83, r.overall().score());
        assertEquals("찰떡", r.overall().level());
        assertThat(r.conflicts()).extracting(TasteMatch.AxisInfo::axis).containsExactly("pace");
        assertThat(r.conflicts().get(0).lowName()).isEqualTo("여유");
        assertThat(r.conflicts().get(0).highName()).isEqualTo("빡빡");
        assertThat(r.tips().get(0)).contains("일정 속도");
    }

    @Test
    void threeMembers_computesAllPairs_andSummaryHasNoUserId() {
        TasteProfile p1 = profile("secret_id_1", "느긋한 자연파", List.of("#여유", "#자연"), -100, -100, 80, 80, 0, 0);
        TasteProfile p2 = profile("secret_id_2", "부지런한 도시파", List.of("#빡빡", "#도시"), 80, 80, -80, 80, 0, 0);
        TasteProfile p3 = profile("secret_id_3", "편안한 먹방파", List.of("#힐링", "#먹방"), 0, -20, 0, 80, 0, 0);

        TasteMatch.Result r = TasteMatch.analyze(List.of(
                new TasteMatch.MemberInput("secret_id_1", "민준", p1),
                new TasteMatch.MemberInput("secret_id_2", "지수", p2),
                new TasteMatch.MemberInput("secret_id_3", "서연", p3)));

        assertThat(r.pairs()).hasSize(3);
        // food, culture, budget 모두 편차 0 → agreements 상위 2개는 food, culture
        assertThat(r.agreements()).extracting(TasteMatch.AxisInfo::axis).containsExactly("food", "culture");
        assertThat(r.conflicts()).extracting(TasteMatch.AxisInfo::axis).contains("pace", "active", "nature");

        String summary = TasteMatch.summarizeForContext(r);
        assertThat(summary).contains("민준", "지수", "서연").doesNotContain("secret_id_1", "secret_id_2");
    }
}
