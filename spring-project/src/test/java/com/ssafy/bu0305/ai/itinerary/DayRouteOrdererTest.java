package com.ssafy.bu0305.ai.itinerary;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.ai.itinerary.CandidatePool.Candidate;

class DayRouteOrdererTest {

    private static final LocalDate D = LocalDate.of(2026, 12, 1);

    private static Candidate c(int no, int type, double lat) {
        return new Candidate(no, "P" + no, type, lat, 129.0, 1, "a", 1);
    }

    private static CandidatePool pool(Candidate... cs) {
        return new CandidatePool(List.of(cs), List.of(), List.of(), Map.of(), List.of(), List.of());
    }

    private static ItineraryDraft.Item item(int seq, int no, String type, String time) {
        return new ItineraryDraft.Item(seq, no, "P" + no, type, time, 60 + no, "r" + no, null);
    }

    private static List<ItineraryDraft.Item> order(List<ItineraryDraft.Item> items, CandidatePool pool) {
        return DayRouteOrderer.order(List.of(new ItineraryDraft.Day(1, D, null, items)), pool).get(0).items();
    }

    @Test
    void zigzag_isSortedByProximity_timesReassigned_seqRenumbered() {
        CandidatePool pool = pool(c(1, 12, 35.00), c(2, 12, 35.50), c(3, 12, 35.01), c(4, 12, 35.51));
        List<ItineraryDraft.Item> out = order(List.of(item(1, 1, "관광지", "10:00"), item(2, 2, "관광지", "11:00"),
                item(3, 3, "관광지", "12:00"), item(4, 4, "관광지", "13:00")), pool);

        assertThat(out).extracting(ItineraryDraft.Item::attractionNo).isIn(List.of(1, 3, 2, 4), List.of(4, 2, 3, 1));
        assertThat(out).extracting(ItineraryDraft.Item::time).containsExactly("10:00", "11:00", "12:00", "13:00");
        assertThat(out).extracting(ItineraryDraft.Item::seq).containsExactly(1, 2, 3, 4);
        ItineraryDraft.Item three = out.stream().filter(i -> i.attractionNo() == 3).findFirst().orElseThrow();
        assertThat(three.stayMin()).isEqualTo(63); // 장소에 붙은 채 이동
        assertThat(three.reason()).isEqualTo("r3");
    }

    @Test
    void restaurants_stayInPlace_withTheirTimes() {
        CandidatePool pool = pool(c(1, 12, 35.00), c(2, 12, 35.50), c(3, 39, 35.20), c(4, 12, 35.01), c(5, 12, 35.51));
        List<ItineraryDraft.Item> out = order(List.of(item(1, 1, "관광지", "10:00"), item(2, 2, "관광지", "11:00"),
                item(3, 3, "음식점", "12:00"), item(4, 4, "관광지", "14:00"), item(5, 5, "관광지", "16:00")), pool);

        assertThat(out.get(2).attractionNo()).isEqualTo(3);
        assertThat(out.get(2).time()).isEqualTo("12:00");
        assertThat(out).extracting(ItineraryDraft.Item::time).containsExactly("10:00", "11:00", "12:00", "14:00", "16:00");
        assertThat(out).extracting(ItineraryDraft.Item::attractionNo).isIn(List.of(1, 4, 3, 2, 5), List.of(5, 2, 3, 4, 1));
    }

    @Test
    void threeOrFewer_unchanged() {
        CandidatePool pool = pool(c(1, 12, 35.00), c(2, 12, 35.50), c(3, 12, 35.01));
        List<ItineraryDraft.Item> in = List.of(item(1, 1, "관광지", "10:00"), item(2, 2, "관광지", "11:00"),
                item(3, 3, "관광지", "12:00"));

        assertThat(order(in, pool)).isEqualTo(in);
    }

    @Test
    void itemWithoutCoords_staysFixed() {
        CandidatePool pool = pool(c(1, 12, 35.00), c(2, 12, 35.50), c(3, 12, 35.01), c(4, 12, 35.51));
        List<ItineraryDraft.Item> out = order(List.of(item(1, 1, "관광지", "10:00"), item(2, 2, "관광지", "11:00"),
                item(3, 777, "관광지", "12:00"), item(4, 4, "관광지", "13:00")), pool);

        assertThat(out.get(2).attractionNo()).isEqualTo(777);
    }

    @Test
    void malformedTime_keepsTimesInPlace() {
        CandidatePool pool = pool(c(1, 12, 35.00), c(2, 12, 35.50), c(3, 12, 35.01), c(4, 12, 35.51));
        List<ItineraryDraft.Item> out = order(List.of(item(1, 1, "관광지", "10:00"), item(2, 2, "관광지", "점심쯤"),
                item(3, 3, "관광지", "12:00"), item(4, 4, "관광지", "13:00")), pool);

        assertThat(out).extracting(ItineraryDraft.Item::attractionNo).isIn(List.of(1, 3, 2, 4), List.of(4, 2, 3, 1));
        // 시각 형식이 깨졌으면 시각은 재배정하지 않고 장소에 붙은 그대로
        assertThat(out).allSatisfy(i -> assertThat(i.time()).isEqualTo(
                Map.of(1, "10:00", 2, "점심쯤", 3, "12:00", 4, "13:00").get(i.attractionNo())));
    }

    @Test
    void alreadyGoodOrder_unchanged() {
        CandidatePool pool = pool(c(1, 12, 35.00), c(2, 12, 35.01), c(3, 12, 35.02), c(4, 12, 35.03));
        List<ItineraryDraft.Item> in = List.of(item(1, 1, "관광지", "10:00"), item(2, 2, "관광지", "11:00"),
                item(3, 3, "관광지", "12:00"), item(4, 4, "관광지", "13:00"));

        assertThat(order(in, pool)).isEqualTo(in);
    }
}
