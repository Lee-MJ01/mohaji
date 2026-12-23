package com.ssafy.bu0305.ai.itinerary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.ai.itinerary.NormalizeResult.Ok;
import com.ssafy.bu0305.ai.itinerary.NormalizeResult.Rejected;
import com.ssafy.bu0305.ai.itinerary.RegionScope.Kind;
import com.ssafy.bu0305.model.dto.Gugun;
import com.ssafy.bu0305.model.dto.Sido;
import com.ssafy.bu0305.model.mapper.RegionMapper;

class RequestNormalizerTest {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private RequestNormalizer normalizer;

    @BeforeEach
    void setUp() {
        RegionMapper mapper = mock(RegionMapper.class);
        when(mapper.selectSidos()).thenReturn(List.of(sido(1, "서울"), sido(6, "부산"), sido(32, "강원특별자치도"),
                sido(39, "제주특별자치도"),
                sido(33, "충청북도"), sido(34, "충청남도"), sido(35, "경상북도"), sido(36, "경상남도"),
                sido(38, "전라남도")));
        when(mapper.selectGuguns(anyInt())).thenReturn(List.of());
        when(mapper.selectGuguns(36)).thenReturn(List.of(gugun(36, 1, "창원시"), gugun(36, 2, "통영시")));
        when(mapper.selectGuguns(34)).thenReturn(List.of(gugun(34, 1, "공주시")));
        when(mapper.selectGuguns(6)).thenReturn(List.of(gugun(6, 1, "강서구"), gugun(6, 2, "해운대구")));
        Clock clock = Clock.fixed(LocalDate.of(2026, 11, 30).atStartOfDay(SEOUL).toInstant(), SEOUL);
        normalizer = new RequestNormalizer(mapper, clock);
    }

    private static Sido sido(int code, String name) {
        Sido s = new Sido();
        s.setSidoCode(code);
        s.setSidoName(name);
        return s;
    }

    private static Gugun gugun(int sido, int code, String name) {
        Gugun g = new Gugun();
        g.setSidoCode(sido);
        g.setGugunCode(code);
        g.setGugunName(name);
        return g;
    }

    private NormalizeResult run(String region, String start, String end) {
        return normalizer.normalize(new ItineraryRequest(region, start, end, null, null, null, null, null, null, null));
    }

    private NormalizedRequest ok(NormalizeResult r) {
        assertThat(r).isInstanceOf(Ok.class);
        return ((Ok) r).request();
    }

    @Test
    void noYear_pastThisYear_meansNextYear() {
        NormalizedRequest n = ok(run("부산", "11/20", "11/22"));
        assertThat(n.start()).isEqualTo(LocalDate.of(2027, 11, 20));
        assertThat(n.end()).isEqualTo(LocalDate.of(2027, 11, 22));
    }

    @Test
    void noYear_future_meansThisYear() {
        NormalizedRequest n = ok(run("부산", "12/20", "12/22"));
        assertThat(n.start()).isEqualTo(LocalDate.of(2026, 12, 20));
        assertThat(n.end()).isEqualTo(LocalDate.of(2026, 12, 22));
    }

    @Test
    void koreanDateFormat_andOpenEnd() {
        NormalizedRequest n = ok(run("부산", "12월 5일", null));
        assertThat(n.start()).isEqualTo(LocalDate.of(2026, 12, 5));
        assertThat(n.end()).isEqualTo(n.start());
        assertThat(n.assumptions()).contains("당일 여행으로 가정했어요");
    }

    @Test
    void pastStart_rejected() {
        assertThat(run("부산", "2026-11-01", "2026-11-02")).isInstanceOf(Rejected.class);
    }

    @Test
    void startBeyond365_rejected() {
        assertThat(run("부산", "2027-12-01", "2027-12-02")).isInstanceOf(Rejected.class);
    }

    @Test
    void over10Days_rejected() {
        assertThat(run("부산", "2026-12-01", "2026-12-11")).isInstanceOf(Rejected.class);
        assertThat(run("부산", "2026-12-01", "2026-12-10")).isInstanceOf(Ok.class);
    }

    @Test
    void missingDate_createsUndatedTripForRequestedNights() {
        NormalizedRequest n = ok(normalizer.normalize(new ItineraryRequest(
                "부산", null, null, null, null, null, null, null, null, 2)));
        assertThat(n.undated()).isTrue();
        assertThat(n.start()).isEqualTo(LocalDate.of(2026, 12, 30));
        assertThat(n.end()).isEqualTo(n.start().plusDays(2));
        assertThat(n.assumptions()).contains(RequestNormalizer.UNDATED_ASSUMPTION)
                .doesNotContain("기간을 몰라 1박 2일로 짰어요");
    }

    @Test
    void missingDateAndNights_defaultsToOneNight() {
        NormalizedRequest n = ok(run("부산", null, null));
        assertThat(n.undated()).isTrue();
        assertThat(n.end()).isEqualTo(n.start().plusDays(1));
        assertThat(n.assumptions()).contains("기간을 몰라 1박 2일로 짰어요");
    }

    @Test
    void dateWithNights_usesNightsInsteadOfDefaultingToDayTrip() {
        NormalizedRequest n = ok(normalizer.normalize(new ItineraryRequest(
                "부산", "12/20", null, null, null, null, null, null, null, 2)));
        assertThat(n.undated()).isFalse();
        assertThat(n.end()).isEqualTo(LocalDate.of(2026, 12, 22));
    }

    @Test
    void nightsOutsideRange_areRejected() {
        assertThat(normalizer.normalize(new ItineraryRequest(
                "부산", null, null, null, null, null, null, null, null, 12)))
                .isEqualTo(new Rejected("일정은 최대 10일까지 만들 수 있어요. 기간을 줄여서 알려주세요."));
        assertThat(normalizer.normalize(new ItineraryRequest(
                "부산", "12/20", null, null, null, null, null, null, null, -1))).isInstanceOf(Rejected.class);
    }

    @Test
    void defaults_addAssumptions() {
        NormalizedRequest n = ok(run("부산", "12/20", "12/22"));
        assertThat(n.people()).isEqualTo(2);
        assertThat(n.style()).isEqualTo("보통");
        assertThat(n.assumptions()).contains("2명으로 가정했어요", "보통 속도로 가정했어요");
    }

    @Test
    void scope_kinds() {
        RegionScope busan = ok(run("부산", "12/20", "12/22")).region();
        assertThat(busan.kind()).isEqualTo(Kind.METRO_CITY);
        assertThat(busan.dailyLimitKm()).isEqualTo(60);

        RegionScope haeundae = ok(run("부산 해운대구", "12/20", "12/22")).region();
        assertThat(haeundae.kind()).isEqualTo(Kind.GUGUN);
        assertThat(haeundae.gugunCode()).isEqualTo(2);
        assertThat(haeundae.dailyLimitKm()).isEqualTo(40);

        RegionScope jeju = ok(run("제주", "12/20", "12/22")).region();
        assertThat(jeju.kind()).isEqualTo(Kind.PROVINCE);
        assertThat(jeju.dailyLimitKm()).isEqualTo(120);

        assertThat(ok(run("강원", "12/20", "12/22")).region().kind()).isEqualTo(Kind.PROVINCE);
    }

    @Test
    void unknownRegion_rejected() {
        NormalizeResult r = run("아틀란티스", "12/20", "12/22");
        assertThat(r).isInstanceOf(Rejected.class);
        assertThat(((Rejected) r).message()).startsWith("어느 지역인지 못 찾았어요");
    }

    @Test
    void region_gyeongnamTongyeong_notGyeongbuk() {
        NormalizedRequest n = ok(run("경상남도 통영시", "12/20", "12/21"));
        assertThat(n.region().sidoCode()).isEqualTo(36);
        assertThat(n.region().kind()).isEqualTo(Kind.GUGUN);
        assertThat(n.region().name()).isEqualTo("경상남도 통영시");
    }

    @Test
    void region_chungnamGongju_notChungbuk() {
        NormalizedRequest n = ok(run("충청남도 공주시", "12/20", "12/21"));
        assertThat(n.region().sidoCode()).isEqualTo(34);
    }

    @Test
    void region_shortAlias_gyeongnam() {
        NormalizedRequest n = ok(run("경남", "12/20", "12/21"));
        assertThat(n.region().sidoCode()).isEqualTo(36);
        assertThat(n.region().kind()).isEqualTo(Kind.PROVINCE);
    }

    @Test
    void region_unknownGugun_keepsSidoAndAssumes() {
        NormalizedRequest n = ok(run("경상남도 없는시", "12/20", "12/21"));
        assertThat(n.region().sidoCode()).isEqualTo(36);
        assertThat(n.region().kind()).isEqualTo(Kind.PROVINCE);
        assertThat(n.assumptions()).anyMatch(a -> a.contains("없는시") && a.contains("경상남도 전체"));
    }

    private NormalizedRequest withPlaces(List<String> places) {
        return ok(normalizer.normalize(new ItineraryRequest("부산", "12/20", "12/21", null, null, null, null, null, places, null)));
    }

    @Test
    void places_null_becomesEmptyList() {
        assertThat(withPlaces(null).places()).isEmpty();
    }

    @Test
    void places_trimmed_shortAndBlankDropped_deduped() {
        List<String> out = withPlaces(java.util.Arrays.asList("  감천문화마을 ", "", "  ", "산", null, "감천문화마을", "감천 문화마을", "국제시장")).places();
        assertThat(out).containsExactly("감천문화마을", "국제시장");
    }

    @Test
    void places_cappedAtFive() {
        List<String> out = withPlaces(List.of("장소하나", "장소둘", "장소셋", "장소넷", "장소다섯", "장소여섯", "장소일곱")).places();
        assertThat(out).containsExactly("장소하나", "장소둘", "장소셋", "장소넷", "장소다섯");
    }

    private NormalizedRequest people(Integer people, String companions) {
        return ((Ok) normalizer.normalize(new ItineraryRequest("부산", null, null, people, companions, null, null, null, null, 1)))
                .request();
    }

    @Test
    void 인원을_모르면_동행으로_어림하고_가정을_남긴다() {
        assertThat(people(null, "친구들").people()).isEqualTo(3);
        assertThat(people(null, "친구들").assumptions()).contains("3명으로 가정했어요");
        assertThat(people(2, "친구들이랑").people()).isEqualTo(3); // AI 가 습관처럼 넣는 2명
        assertThat(people(null, "혼자").people()).isEqualTo(1);
        assertThat(people(null, "여자친구").people()).isEqualTo(2);
        assertThat(people(null, "4인 가족").people()).isEqualTo(4);
        assertThat(people(null, "친구 3명").people()).isEqualTo(4);
        assertThat(people(null, null).assumptions()).contains("2명으로 가정했어요");
        assertThat(people(5, "친구들").people()).isEqualTo(5);
        assertThat(people(5, "친구들").assumptions()).noneMatch(a -> a.contains("명으로 가정"));
    }

    @Test
    void 한_시도의_여러_구군을_모두_읽는다() {
        for (String text : List.of("부산 해운대구, 강서구", "부산 해운대, 부산 강서", "부산 해운대구·강서구", "부산 해운대구 강서구")) {
            RegionScope s = normalizer.scope(text);
            assertThat(s.gugunCodes()).as(text).containsExactly(2, 1);
            assertThat(s.gugunCode()).isNull();
            assertThat(s.name()).isEqualTo("부산 해운대구·강서구");
            assertThat(s.kind()).isEqualTo(Kind.METRO_CITY);
            assertThat(s.gugunName(1)).isEqualTo("강서구");
            assertThat(s.covers(3)).isFalse();
        }
        // 저장한 이름으로 다시 읽어도 같은 지역이다 (수정 때 이름으로 이어받는다)
        assertThat(normalizer.scope("부산 해운대구·강서구").gugunCodes()).containsExactly(2, 1);
        assertThat(normalizer.scope("부산 해운대구").gugunCode()).isEqualTo(2);
        assertThat(normalizer.scope("부산").covers(99)).isTrue();
    }

    @Test
    void 여러_구군_중_없는_곳은_빼고_알린다() {
        NormalizedRequest r = ((Ok) run("부산 해운대구, 없는구", null, null)).request();
        assertThat(r.region().gugunCode()).isEqualTo(2);
        assertThat(r.assumptions()).contains("없는구은(는) 부산에서 찾지 못해 빼고 짰어요");
    }

    // ---------- 기준 초안 이어받기 ----------

    private static ItineraryDraft base(LocalDate start, int people, String companions, List<String> assumptions) {
        ItineraryDraft.Item it = new ItineraryDraft.Item(1, 1, "해운대", "관광지", "10:00", 60, "r", null);
        return new ItineraryDraft("b", "c", "부산 해운대구 2박 3일", new ItineraryDraft.Region(6, 2, "부산 해운대구"), start,
                start == null ? null : start.plusDays(2), people, assumptions, "AI",
                java.util.stream.IntStream.rangeClosed(1, 3).mapToObj(i -> new ItineraryDraft.Day(i, null, null, List.of(it)))
                        .toList(),
                List.of(), List.of(), null, start == null, companions, "바다", "CAR", List.of(), List.of("회"), null);
    }

    private BaseDraft.Merged merge(ItineraryRequest r, ItineraryDraft base) {
        return BaseDraft.merge(r, base, normalizer);
    }

    private static ItineraryRequest note(String region, Integer people, String companions, String text) {
        return new ItineraryRequest(region, null, null, people, companions, null, "b", text, null, null);
    }

    @Test
    void 말하지_않은_값은_모두_기준_초안에서_이어받는다() {
        LocalDate start = LocalDate.of(2027, 1, 16);
        ItineraryRequest r = merge(note(null, null, null, "둘째날 널널하게"), base(start, 4, "가족", List.of())).request();

        assertThat(r).isEqualTo(new ItineraryRequest("부산 해운대구", "2027-01-16", "2027-01-18", 4, "가족", "바다", "b",
                "둘째날 널널하게", null, null, "CAR", null, List.of("회"), null));
    }

    @Test
    void 날짜와_기간은_새로_말한_것만_바뀐다() {
        LocalDate start = LocalDate.of(2027, 1, 16);
        ItineraryDraft dated = base(start, 2, null, List.of());
        ItineraryRequest longer = merge(new ItineraryRequest(null, null, null, null, null, null, "b", null, null, 3), dated)
                .request();
        assertThat(longer.startDate()).isEqualTo("2027-01-16");
        assertThat(longer.endDate()).isNull();
        assertThat(longer.nights()).isEqualTo(3);
        ItineraryRequest moved = merge(new ItineraryRequest(null, "2/1", null, null, null, null, "b", null, null, null), dated)
                .request();
        assertThat(moved.startDate()).isEqualTo("2/1");
        assertThat(moved.nights()).isEqualTo(2);
        ItineraryRequest undated = merge(note(null, null, null, "카페 추가"), base(null, 2, null, List.of())).request();
        assertThat(undated.startDate()).isNull();
        assertThat(undated.nights()).isEqualTo(2);
    }

    @Test
    void 인원은_말했을_때만_바뀐다() {
        ItineraryDraft alone = base(null, 1, "혼자", List.of());
        assertThat(merge(note(null, 2, null, "둘째날 널널하게"), alone).request().people()).isEqualTo(1);
        assertThat(merge(note(null, 2, null, "2명으로 바꿔줘"), alone).request().people()).isEqualTo(2);
        assertThat(merge(note(null, 3, null, "3명이서 가기로 했어"), alone).request().companions()).isNull();
        ItineraryDraft four = base(null, 4, "가족", List.of());
        assertThat(merge(note(null, 1, null, "해산물은 빼줘 한 명이 못 먹어"), four).request().people()).isEqualTo(4);
        assertThat(merge(note(null, 1, null, "해산물은 빼줘 한 명이 못 먹어"), four).request().avoid()).containsExactly("회", "해산물");
        // 혼자 → 친구들 : 기존 인원과 맞지 않으니 다시 어림한다
        assertThat(merge(note(null, null, "친구들", "친구들도 같이 가"), alone).request().people()).isNull();
    }

    @Test
    void 지역은_넓히기와_바꾸기를_구별한다() {
        ItineraryDraft b = base(null, 2, null, List.of());
        assertThat(merge(note("부산", null, null, "카페 추가"), b))
                .satisfies(m -> assertThat(m.region()).isEqualTo(BaseDraft.Region.SAME))
                .satisfies(m -> assertThat(m.request().region()).isEqualTo("부산 해운대구"));
        assertThat(merge(note("부산 해운대구, 강서구", null, null, "강서구도 가고 싶어"), b).region())
                .isEqualTo(BaseDraft.Region.EXPANDED);
        BaseDraft.Merged also = merge(note("부산 강서구", null, null, "강서구도 들르고 싶어"), b);
        assertThat(also.region()).isEqualTo(BaseDraft.Region.EXPANDED);
        assertThat(normalizer.scope(also.request().region()).gugunCodes()).containsExactly(2, 1);
        assertThat(merge(note("부산 강서구", null, null, "해운대 말고 강서구로 바꿔줘"), b).region())
                .isEqualTo(BaseDraft.Region.CHANGED);
        assertThat(merge(note("부산 강서구", null, null, "둘째 날은 강서구로 바꿔줘"), b).region())
                .isEqualTo(BaseDraft.Region.EXPANDED);
        assertThat(merge(note("제주", null, null, "제주로 바꿔줘"), b).region()).isEqualTo(BaseDraft.Region.CHANGED);
    }

    @Test
    void 바뀌지_않은_가정만_이어받는다() {
        ItineraryDraft b = base(null, 3, "친구들", List.of(RequestNormalizer.UNDATED_ASSUMPTION, "3명으로 가정했어요", "기간을 몰라 1박 2일로 짰어요"));
        ItineraryRequest asked = note(null, null, null, "카페 추가");
        NormalizedRequest same = ((Ok) normalizer.normalize(merge(asked, b).request())).request();
        assertThat(BaseDraft.assumptions(b, asked, same, BaseDraft.Region.SAME)).containsExactlyElementsOf(b.assumptions());

        ItineraryRequest dated = new ItineraryRequest(null, "1/16", null, 4, null, null, "b", "4명이서 1월 16일에 가", null, 2);
        NormalizedRequest changed = ((Ok) normalizer.normalize(merge(dated, b).request())).request();
        assertThat(BaseDraft.assumptions(b, dated, changed, BaseDraft.Region.SAME)).isEmpty();
        assertThat(changed.start()).isEqualTo(LocalDate.of(2027, 1, 16));
    }

    @Test
    void 속도_말만_스타일로_오면_원래_스타일을_지키고_고칠_내용으로_본다() {
        ItineraryRequest r = merge(new ItineraryRequest(null, null, null, null, null, "여유롭게", "b", null, null, null),
                base(null, 2, null, List.of())).request();
        assertThat(r.style()).isEqualTo("바다");
        assertThat(r.refineNote()).isEqualTo("여유롭게");
    }
}
