package com.ssafy.bu0305.ai.itinerary;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.ai.itinerary.CandidatePool.Candidate;
import com.ssafy.bu0305.ai.itinerary.IssueJudge.JudgedIssue;
import com.ssafy.bu0305.ai.itinerary.RegionScope.Kind;
import com.ssafy.bu0305.model.dto.News;

class DraftValidatorTest {

    private static final LocalDate D = LocalDate.of(2026, 12, 1);
    private static final RegionScope METRO = new RegionScope(6, null, "부산", Kind.METRO_CITY);
    private final DraftValidator validator = new DraftValidator();

    private static ItineraryDraft.Item item(int seq, int no, String name) {
        return new ItineraryDraft.Item(seq, no, name, "관광지", "10:00", 60, "r", null);
    }

    private static CandidatePool pool(List<News> news, Map<LocalDate, ItineraryDraft.Weather> weather) {
        return new CandidatePool(List.of(new Candidate(1, "A", 12, 35.0, 129.0, 1, "a", 1),
                new Candidate(2, "B", 12, 35.001, 129.0, 1, "a", 1),
                new Candidate(3, "C", 12, 35.002, 129.0, 1, "a", 1),
                new Candidate(9, "Far", 12, 35.8, 129.0, 1, "a", 1)), List.of(), List.of(), weather, news,
                List.of());
    }

    private static News news(int id) {
        News n = new News();
        n.setNewsId(id);
        n.setLink("http://n/" + id);
        n.setTitle("t" + id);
        return n;
    }

    @Test
    void validator_removesUnknownAndDuplicate() {
        var day = new ItineraryDraft.Day(1, D, null,
                List.of(item(1, 1, "A"), item(2, 777, ""), item(3, 1, "A"), item(4, 2, "B")));
        var v = validator.validate(List.of(day), List.of(), pool(List.of(), Map.of()), METRO);
        assertThat(v.days().get(0).items()).extracting(ItineraryDraft.Item::attractionNo).containsExactly(1, 2);
        assertThat(v.days().get(0).items()).extracting(ItineraryDraft.Item::seq).containsExactly(1, 2);
        assertThat(v.overLimitDay()).isNull();
    }

    private static ItineraryDraft.Item itemWithAlt(int seq, int no, String name, int altNo, String altName) {
        return new ItineraryDraft.Item(seq, no, name, "음식점", "12:00", 60, "r", new ItineraryDraft.Alt(altNo, altName));
    }

    @Test
    void validator_removesIndoorAlt_thatIsTheItemItself() {
        var day = new ItineraryDraft.Day(1, D, null, List.of(itemWithAlt(1, 1, "A", 1, "A"), itemWithAlt(2, 2, "B", 3, "C")));

        var v = validator.validate(List.of(day), List.of(), pool(List.of(), Map.of()), METRO);

        assertThat(v.days().get(0).items().get(0).indoorAlt()).isNull();
        assertThat(v.days().get(0).items().get(1).indoorAlt()).isEqualTo(new ItineraryDraft.Alt(3, "C"));
    }

    @Test
    void validator_removesIndoorAlt_outsideCandidates() {
        var day = new ItineraryDraft.Day(1, D, null, List.of(itemWithAlt(1, 1, "A", 4242, "모르는곳")));

        var v = validator.validate(List.of(day), List.of(), pool(List.of(), Map.of()), METRO);

        assertThat(v.days().get(0).items()).hasSize(1);
        assertThat(v.days().get(0).items().get(0).indoorAlt()).isNull();
    }

    @Test
    void validator_dropsIssueWithoutSource() {
        var judged = List.of(new JudgedIssue("avoid", "A", "공사", " news ", 5),
                new JudgedIssue("AVOID", "B", "x", "NEWS", 99),
                new JudgedIssue("AVOID", "C", "x", null, 5),
                new JudgedIssue("AVOID", "D", "x", "WEATHER", null),
                new JudgedIssue("IGNORE", "E", "x", "NEWS", 5));
        var v = validator.validate(List.of(), judged, pool(List.of(news(5)), Map.of()), METRO);
        assertThat(v.issues()).hasSize(1);
        assertThat(v.issues().get(0).kind()).isEqualTo("AVOID");
        assertThat(v.issues().get(0).source().link()).isEqualTo("http://n/5");
        assertThat(v.issues().get(0).source().title()).isEqualTo("t5");

        var w = validator.validate(List.of(), List.of(new JudgedIssue("RECOMMEND", "D", "x", "WEATHER", null)),
                pool(List.of(), Map.of(D, new ItineraryDraft.Weather("비", "rain"))), METRO);
        assertThat(w.issues()).hasSize(1);
    }

    @Test
    void validator_flagsOverLimit_metro60() {
        var ok = new ItineraryDraft.Day(1, D, null, List.of(item(1, 1, "A"), item(2, 2, "B")));
        var far = new ItineraryDraft.Day(2, D.plusDays(1), null, List.of(item(1, 3, "C"), item(2, 9, "Far")));
        var v = validator.validate(List.of(ok, far), List.of(), pool(List.of(), Map.of()), METRO);
        assertThat(v.overLimitDay()).isEqualTo(2);
    }
}
