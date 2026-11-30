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
                null, List.of(), null, null);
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
