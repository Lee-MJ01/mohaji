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
}
