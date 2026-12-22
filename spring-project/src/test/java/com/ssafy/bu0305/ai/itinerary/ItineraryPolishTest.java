package com.ssafy.bu0305.ai.itinerary;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.ai.itinerary.CandidatePool.Candidate;

/** 06-3: 숙소 끝 고정, 실내 대안 재선택, 경고 중복·누락, 뉴스 제목 정리 */
class ItineraryPolishTest {

    private static final LocalDate D = LocalDate.of(2026, 12, 1);

    private static Candidate c(int no, int type, double lat, double lng) {
        return new Candidate(no, "P" + no, type, lat, lng, 1, "a", 1);
    }

    private static CandidatePool pool(Candidate... cs) {
        return new CandidatePool(List.of(cs), List.of(), List.of(), Map.of(), List.of(), List.of());
    }

    private static ItineraryDraft.Item item(int seq, int no, String time, Integer alt) {
        return new ItineraryDraft.Item(seq, no, "P" + no, "x", time, 60, "r", alt == null ? null
                : new ItineraryDraft.Alt(alt, "P" + alt));
    }

    private static ItineraryDraft.Day day(ItineraryDraft.Item... items) {
        return new ItineraryDraft.Day(1, D, null, List.of(items));
    }

    // ---- T1
    @Test
    void lodging_movesToEnd_timesReassigned() {
        CandidatePool p = pool(c(1, 12, 35.0, 129), c(2, 32, 35.01, 129), c(3, 12, 35.02, 129));
        ItineraryDraft.Day out = DayRouteOrderer.order(List.of(day(item(1, 1, "10:00", null),
                item(2, 2, "12:00", null), item(3, 3, "14:00", null))), p).get(0);
        assertThat(out.items()).extracting(ItineraryDraft.Item::attractionNo).containsExactly(1, 3, 2);
        assertThat(out.items()).extracting(ItineraryDraft.Item::time).containsExactly("10:00", "12:00", "14:00");
        assertThat(out.items()).extracting(ItineraryDraft.Item::seq).containsExactly(1, 2, 3);
    }

    @Test
    void lodging_staysLast_whenOrderingFourOrMore_onlyLastLodgingMoves() {
        CandidatePool p = pool(c(1, 12, 35.00, 129), c(2, 32, 35.50, 129), c(3, 12, 35.01, 129),
                c(4, 12, 35.51, 129), c(5, 32, 35.02, 129));
        ItineraryDraft.Day out = DayRouteOrderer.order(List.of(day(item(1, 1, "09:00", null),
                item(2, 2, "10:00", null), item(3, 3, "11:00", null), item(4, 4, "12:00", null),
                item(5, 5, "13:00", null))), p).get(0);
        assertThat(out.items().get(4).attractionNo()).isEqualTo(5);
    }

    // ---- T2
    private static ItineraryDraft.Day plain(ItineraryDraft.Item... items) {
        return day(items);
    }

    @Test
    void alt_farAlt_replacedByNearestIndoor() {
        CandidatePool p = pool(c(1, 12, 35.0, 129), c(10, 14, 36.5, 129) /* far */, c(11, 14, 35.05, 129));
        ItineraryDraft.Day out = IndoorAltPicker.repick(List.of(plain(item(1, 1, "10:00", 10))), p).get(0);
        assertThat(out.items().get(0).indoorAlt().attractionNo()).isEqualTo(11);
    }

    @Test
    void alt_overused_isSpread() {
        CandidatePool p = pool(c(1, 12, 35.0, 129), c(2, 12, 35.01, 129), c(3, 12, 35.02, 129),
                c(4, 12, 35.03, 129), c(10, 14, 35.04, 129), c(11, 14, 35.10, 129));
        ItineraryDraft.Day out = IndoorAltPicker.repick(List.of(plain(item(1, 1, "9:00", 10), item(2, 2, "10:00", 10),
                item(3, 3, "11:00", 10), item(4, 4, "12:00", 10))), p).get(0);
        long on10 = out.items().stream().filter(i -> i.indoorAlt() != null && i.indoorAlt().attractionNo() == 10)
                .count();
        assertThat(on10).isLessThanOrEqualTo(2);
        assertThat(out.items()).allSatisfy(i -> assertThat(i.indoorAlt()).isNotNull());
    }

    @Test
    void alt_noneWithin15km_isNull() {
        CandidatePool p = pool(c(1, 12, 35.0, 129), c(10, 14, 36.5, 129));
        ItineraryDraft.Day out = IndoorAltPicker.repick(List.of(plain(item(1, 1, "10:00", 10))), p).get(0);
        assertThat(out.items().get(0).indoorAlt()).isNull();
    }

    @Test
    void alt_excludesPlacesAlreadyInDay_andSkipsRestaurantsAndIndoor() {
        CandidatePool p = pool(c(1, 12, 35.0, 129), c(10, 14, 35.01, 129), c(11, 14, 35.05, 129),
                c(2, 39, 35.0, 129), c(3, 14, 35.0, 129));
        ItineraryDraft.Day out = IndoorAltPicker.repick(List.of(plain(item(1, 1, "10:00", 10),
                item(2, 10, "11:00", null), item(3, 2, "12:00", 12), item(4, 3, "13:00", 12))), p).get(0);
        assertThat(out.items().get(0).indoorAlt().attractionNo()).isEqualTo(11); // 10 은 그날 일정에 있음
        assertThat(out.items().get(2).indoorAlt().attractionNo()).isEqualTo(12); // 음식점은 그대로
        assertThat(out.items().get(3).indoorAlt().attractionNo()).isEqualTo(12); // 실내 장소는 그대로
    }

    @Test
    void alt_otherDayPlaceAndCrossAlt_areNotUsed() {
        // 1일차 1번의 대안이 2일차 장소(2), 실내 장소(3)끼리 서로를 대안으로 말한 경우 모두 일정 밖 장소로 바뀌거나 비워진다
        CandidatePool p = pool(c(1, 12, 35.0, 129), c(2, 12, 35.01, 129), c(3, 14, 35.02, 129),
                c(4, 14, 35.03, 129), c(11, 14, 35.05, 129));
        ItineraryDraft.Day d1 = new ItineraryDraft.Day(1, D, null, List.of(item(1, 1, "10:00", 2), item(2, 3, "12:00", 4)));
        ItineraryDraft.Day d2 = new ItineraryDraft.Day(2, D, null, List.of(item(1, 2, "10:00", null), item(2, 4, "12:00", 3)));
        List<ItineraryDraft.Day> out = IndoorAltPicker.repick(List.of(d1, d2), p);
        assertThat(out.get(0).items().get(0).indoorAlt().attractionNo()).isEqualTo(11); // 일정에 없는 곳으로
        assertThat(out.get(0).items().get(1).indoorAlt()).isNull(); // 4 는 일정에 있다
        assertThat(out.get(1).items().get(1).indoorAlt()).isNull(); // 3 도 일정에 있다
    }

    @Test
    void alt_indoorOverusedSameMuseum_isCappedToMaxUse() {
        // 시장(38) 등 실내 항목 5곳에 모두 같은 박물관(10)이 대안으로 붙어도 최대 2번까지만 남는다
        CandidatePool p = pool(c(1, 38, 35.0, 129), c(2, 38, 35.01, 129), c(3, 38, 35.02, 129),
                c(4, 38, 35.03, 129), c(5, 38, 35.04, 129), c(10, 14, 35.05, 129));
        ItineraryDraft.Day d1 = plain(item(1, 1, "09:00", 10), item(2, 2, "11:00", 10),
                item(3, 3, "13:00", 10), item(4, 4, "15:00", 10), item(5, 5, "17:00", 10));
        ItineraryDraft.Day out = IndoorAltPicker.repick(List.of(d1), p).get(0);
        long on10 = out.items().stream().filter(i -> i.indoorAlt() != null && i.indoorAlt().attractionNo() == 10).count();
        assertThat(on10).isLessThanOrEqualTo(IndoorAltPicker.MAX_USE);
    }

    @Test
    void alt_goodAlt_isKept_andWeatherDaysUntouched() {
        CandidatePool p = pool(c(1, 12, 35.0, 129), c(10, 14, 35.05, 129), c(11, 14, 35.01, 129));
        ItineraryDraft.Day keep = IndoorAltPicker.repick(List.of(plain(item(1, 1, "10:00", 10))), p).get(0);
        assertThat(keep.items().get(0).indoorAlt().attractionNo()).isEqualTo(10);
        ItineraryDraft.Weather w = new ItineraryDraft.Weather("비", "rain");
        ItineraryDraft.Day rainy = new ItineraryDraft.Day(1, D, w, List.of(item(1, 1, "10:00", null)));
        assertThat(IndoorAltPicker.repick(List.of(rainy), p).get(0).items().get(0).indoorAlt()).isNull();
    }

    @Test
    void alt_lodgingAlt_isReplacedByNearestIndoor() {
        CandidatePool p = pool(c(1, 12, 35.0, 129), c(20, 32, 35.01, 129), c(11, 14, 35.05, 129));
        ItineraryDraft.Day out = IndoorAltPicker.repick(List.of(plain(item(1, 1, "10:00", 20))), p).get(0);
        assertThat(out.items().get(0).indoorAlt().attractionNo()).isEqualTo(11);
    }

    @Test
    void alt_lodgingItem_hasNoAlt() {
        CandidatePool p = pool(c(1, 12, 35.0, 129), c(2, 32, 35.01, 129), c(11, 14, 35.05, 129));
        ItineraryDraft.Day out = IndoorAltPicker.repick(List.of(plain(item(1, 1, "10:00", 11),
                item(2, 2, "18:00", 11))), p).get(0);
        assertThat(out.items().get(0).indoorAlt().attractionNo()).isEqualTo(11);
        assertThat(out.items().get(1).indoorAlt()).isNull();
    }

    // ---- T3, T4
    @Test
    void warnings_notFoundWins_overNotPlaced() {
        Set<String> w = DraftWarnings.build(List.of("'감천문화마을'은(는) 여행지 자료에서 찾지 못했어요"), List.of(),
                List.of("감천문화마을", "국제시장"), List.of("감천문화마을"), pool(), List.of());
        assertThat(w).containsExactly("'감천문화마을'은(는) 여행지 자료에서 찾지 못했어요",
                "요청한 '국제시장'은(는) 일정에 넣지 못했어요");
    }

    @Test
    void warnings_requestedFoundButMissingFromDays_addsWarning_once() {
        Candidate k = new Candidate(5, "국제시장", 12, 35, 129, 1, "a", 1);
        CandidatePool p = pool(k, c(6, 12, 35, 129));
        Set<String> w = DraftWarnings.build(List.of(), List.of(), List.of(), List.of("국제 시장"), p,
                List.of(day(item(1, 6, "10:00", null))));
        assertThat(w).containsExactly("요청한 '국제 시장'은(는) 일정에 넣지 못했어요");
        // 이미 같은 이름 경고가 있으면 추가하지 않음
        assertThat(DraftWarnings.build(List.of(), List.of(), List.of("국제 시장"), List.of("국제 시장"), p,
                List.of(day(item(1, 6, "10:00", null))))).hasSize(1);
        // 일정에 들어갔으면 경고 없음
        assertThat(DraftWarnings.build(List.of(), List.of(), List.of(), List.of("국제시장"), p,
                List.of(day(item(1, 5, "10:00", null))))).isEmpty();
    }

    /** 불국사를 요청했는데 이름이 비슷한 식당만 들어가면 알린다 */
    @Test
    void warnings_onlySimilarRestaurantPlaced_isNotCountedAsRequested() {
        Candidate temple = new Candidate(5, "경주 불국사 [유네스코 세계유산]", 12, 35, 129, 1, "a", 1);
        Candidate noodle = new Candidate(6, "불국사밀면", 39, 35, 129, 1, "a", 1);
        CandidatePool p = pool(temple, noodle);
        assertThat(DraftWarnings.build(List.of(), List.of(), List.of(), List.of("불국사"), p,
                List.of(day(item(1, 6, "12:00", null))))).containsExactly("요청한 '불국사'은(는) 일정에 넣지 못했어요");
        assertThat(DraftWarnings.build(List.of(), List.of(), List.of(), List.of("불국사"), p,
                List.of(day(item(1, 5, "10:00", null), item(2, 6, "12:00", null))))).isEmpty();
        // 식당을 요청했으면 식당이 들어간 것으로 충분하다
        assertThat(DraftWarnings.build(List.of(), List.of(), List.of(), List.of("불국사밀면"), p,
                List.of(day(item(1, 6, "12:00", null))))).isEmpty();
    }

    // ---- T5
    @Test
    void newsTitle_cleaning() {
        assertThat(NewsTitleCleaner.clean("[기획] 부산 관광 활성화 - 영남일보")).isEqualTo("부산 관광 활성화");
        assertThat(NewsTitleCleaner.clean("【속보】[단독] 해운대 행사 | 부산일보")).isEqualTo("해운대 행사");
        assertThat(NewsTitleCleaner.clean("가".repeat(50))).isEqualTo("가".repeat(40) + "…");
        assertThat(NewsTitleCleaner.clean("[속보]")).isEqualTo("[속보]");
        assertThat(NewsTitleCleaner.clean("  평범한 제목  ")).isEqualTo("평범한 제목");
        assertThat(NewsTitleCleaner.clean("A-B 합성어 제목")).isEqualTo("A-B 합성어 제목");
    }
}
