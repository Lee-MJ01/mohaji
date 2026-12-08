package com.ssafy.bu0305.ai.itinerary;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.ai.itinerary.CandidatePool.Candidate;
import com.ssafy.bu0305.ai.itinerary.RegionScope.Kind;

class SimpleComposerTest {

    private static final LocalDate START = LocalDate.of(2026, 12, 1);
    private final SimpleComposer composer = new SimpleComposer();

    private static NormalizedRequest req(Kind kind, int days) {
        return new NormalizedRequest(new RegionScope(6, null, "부산", kind), START, START.plusDays(days - 1), 2, null,
                null, List.of(), null, null, List.of(), false);
    }

    private static CandidatePool pool(List<Candidate> c) {
        return new CandidatePool(c, List.of(), List.of(), Map.of(), List.of(), List.of());
    }

    /** 구군 1 은 위도 35.0 근처, 구군 2 는 36.0 근처 */
    private static List<Candidate> sample(int attractions, int restaurants) {
        List<Candidate> list = new ArrayList<>();
        for (int i = 0; i < attractions; i++) {
            int gugun = i % 2 == 0 ? 1 : 2;
            list.add(new Candidate(100 + i, "관광" + i, 12, (gugun == 1 ? 35.0 : 36.0) + i * 0.001, 129.0, gugun, "a",
                    1000 - i));
        }
        for (int i = 0; i < restaurants; i++) {
            list.add(new Candidate(500 + i, "식당" + i, 39, 35.0 + i * 0.002, 129.0, 1, "a", 10));
        }
        return list;
    }

    private static long count(ItineraryDraft.Day d, String type) {
        return d.items().stream().filter(i -> i.contentType().equals(type)).count();
    }

    @Test
    void threeDays_4attractions2meals_each() {
        List<ItineraryDraft.Day> days = composer.compose(req(Kind.METRO_CITY, 3), pool(sample(12, 6)));

        assertThat(days).hasSize(3);
        for (ItineraryDraft.Day d : days) {
            assertThat(count(d, "관광지")).isEqualTo(4);
            assertThat(count(d, "음식점")).isEqualTo(2);
            assertThat(d.items()).extracting(ItineraryDraft.Item::time)
                    .containsExactly("10:00", "12:00", "14:00", "16:00", "18:00", "20:00");
        }
        assertThat(days.get(1).date()).isEqualTo(START.plusDays(1));
        assertThat(days.stream().flatMap(d -> d.items().stream()).map(ItineraryDraft.Item::attractionNo))
                .doesNotHaveDuplicates();
        assertThat(days.get(0).items().get(0).attractionNo()).isEqualTo(100);
    }

    @Test
    void province_singleGugunPerDay() {
        List<Candidate> cands = sample(16, 4);
        List<ItineraryDraft.Day> days = composer.compose(req(Kind.PROVINCE, 2), pool(cands));

        Map<Integer, Integer> gugunByNo = new HashMap<>();
        cands.forEach(c -> gugunByNo.put(c.attractionNo(), c.gugunCode()));
        assertThat(days).hasSize(2);
        for (ItineraryDraft.Day d : days) {
            assertThat(d.items().stream().filter(i -> i.contentType().equals("관광지"))
                    .map(i -> gugunByNo.get(i.attractionNo())).distinct()).hasSize(1);
        }
    }

    @Test
    void province_restaurantsAlsoFromDaysGugun() {
        List<Candidate> cands = new ArrayList<>(sample(8, 0));
        // 구군 2 식당이 관광지 바로 옆, 구군 1 식당은 멀리 : 구군 1 날에는 구군 1 식당만 써야 한다
        cands.add(new Candidate(600, "다른구식당", 39, 35.0005, 129.0, 2, "a", 10));
        cands.add(new Candidate(601, "다른구식당2", 39, 35.0006, 129.0, 2, "a", 10));
        cands.add(new Candidate(602, "같은구식당", 39, 35.3, 129.0, 1, "a", 10));
        List<ItineraryDraft.Day> days = composer.compose(req(Kind.PROVINCE, 1), pool(cands));

        Map<Integer, Integer> gugunByNo = new HashMap<>();
        cands.forEach(c -> gugunByNo.put(c.attractionNo(), c.gugunCode()));
        List<ItineraryDraft.Item> meals = days.get(0).items().stream().filter(i -> i.contentType().equals("음식점"))
                .toList();
        assertThat(meals).extracting(ItineraryDraft.Item::attractionNo).containsExactly(602);
        assertThat(meals.stream().map(i -> gugunByNo.get(i.attractionNo())).distinct()).containsExactly(1);
    }

    @Test
    void picksThreeNearestToSeed_notGreedyChain() {
        // 시드 S(35.0). 북쪽 A(+0.10) B(+0.20), 남쪽 C(-0.15) E(-0.18), 멀리 D(-0.50)
        // 시드와 가까운 3개 = A, C, E / 연쇄(A 다음 B) 방식이면 A, B, C
        List<Candidate> cands = List.of(
                new Candidate(1, "S", 12, 35.0, 129.0, 1, "a", 100),
                new Candidate(2, "A", 12, 35.10, 129.0, 1, "a", 50),
                new Candidate(3, "B", 12, 35.20, 129.0, 1, "a", 40),
                new Candidate(4, "C", 12, 34.85, 129.0, 1, "a", 30),
                new Candidate(5, "E", 12, 34.82, 129.0, 1, "a", 20),
                new Candidate(6, "D", 12, 34.50, 129.0, 1, "a", 10));
        List<ItineraryDraft.Day> days = composer.compose(req(Kind.GUGUN, 1), pool(cands));

        assertThat(days.get(0).items()).extracting(ItineraryDraft.Item::attractionNo)
                .containsExactlyInAnyOrder(1, 2, 4, 5);
    }

    @Test
    void fewCandidates_returnsShorterDays() {
        List<ItineraryDraft.Day> days = composer.compose(req(Kind.GUGUN, 3), pool(sample(5, 1)));

        assertThat(days).hasSize(2);
        assertThat(count(days.get(1), "관광지")).isEqualTo(1);
        assertThat(count(days.get(1), "음식점")).isZero();
    }

    @Test
    void noAttractions_returnsNoDays() {
        assertThat(composer.compose(req(Kind.GUGUN, 2), pool(sample(0, 3)))).isEmpty();
    }
}
