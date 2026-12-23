package com.ssafy.bu0305.ai.itinerary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.ssafy.bu0305.ai.itinerary.CandidatePool.Candidate;
import com.ssafy.bu0305.ai.itinerary.ItineraryDraft.Move;
import com.ssafy.bu0305.ai.itinerary.RegionScope.Kind;
import com.ssafy.bu0305.model.mapper.AttractionMapper;

/** U4 MultiCityPlanner 테스트 */
class MultiCityPlannerTest {

    private static final LocalDate D1 = LocalDate.of(2026, 12, 1);
    private static final LocalDate D2 = D1.plusDays(1);
    private static final LocalDate D3 = D1.plusDays(2);
    private static final RegionScope SEOUL = new RegionScope(1, null, "서울", Kind.METRO_CITY);
    private static final RegionScope BUSAN = new RegionScope(6, null, "부산", Kind.METRO_CITY);

    CandidateCollector collector;
    IssueJudge judge;
    ItineraryComposer composer;
    SimpleComposer simpleComposer;
    ItineraryRoutePlanner routePlanner;
    DraftValidator validator;
    CityTransit cityTransit;
    MultiCityPlanner planner;

    @BeforeEach
    void setUp() {
        collector = mock(CandidateCollector.class);
        judge = mock(IssueJudge.class);
        composer = mock(ItineraryComposer.class);
        simpleComposer = new SimpleComposer();
        routePlanner = new ItineraryRoutePlanner(mock(AttractionMapper.class));
        validator = new DraftValidator();
        cityTransit = mock(CityTransit.class);
        planner = new MultiCityPlanner(collector, judge, composer, simpleComposer, routePlanner, validator, cityTransit,
                Runnable::run);

        when(judge.judge(any(), any())).thenReturn(List.of());
        when(cityTransit.coords(SEOUL)).thenReturn(new double[] { 37.5665, 126.9780 });
        when(cityTransit.coords(BUSAN)).thenReturn(new double[] { 35.1796, 129.0756 });
        when(collector.restaurantsNear(any(), any())).thenReturn(List.of());
    }

    private static List<Candidate> seoulCands() {
        List<Candidate> c = new ArrayList<>();
        for (int i = 1; i <= 8; i++) {
            c.add(new Candidate(100 + i, "서울명소" + i, 12, 37.56 + i * 0.002, 126.97, 1, "서울 종로구", 100 - i));
        }
        c.add(new Candidate(120, "서울점심1", 39, 37.565, 126.975, 1, "서울 종로구", 90));
        c.add(new Candidate(121, "서울저녁1", 39, 37.566, 126.976, 1, "서울 종로구", 89));
        c.add(new Candidate(122, "서울점심2", 39, 37.567, 126.977, 1, "서울 종로구", 88));
        c.add(new Candidate(123, "서울저녁2", 39, 37.568, 126.978, 1, "서울 종로구", 87));
        c.add(new Candidate(130, "서울호텔", 32, 37.569, 126.979, 1, "서울 종로구", 85));
        return c;
    }

    private static List<Candidate> busanCands() {
        List<Candidate> c = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            c.add(new Candidate(200 + i, "부산명소" + i, 12, 35.16 + i * 0.002, 129.15, 2, "부산 해운대구", 100 - i));
        }
        c.add(new Candidate(220, "부산점심", 39, 35.165, 129.155, 2, "부산 해운대구", 90));
        c.add(new Candidate(221, "부산저녁", 39, 35.166, 129.156, 2, "부산 해운대구", 89));
        c.add(new Candidate(230, "부산호텔", 32, 35.167, 129.157, 2, "부산 해운대구", 85));
        return c;
    }

    private static ItineraryDraft.Item item(int seq, int no, String name, String type, String time, int stay) {
        return new ItineraryDraft.Item(seq, no, name, type, time, stay, "좋아요", null);
    }

    private static Move ktx(int dayNo, String from, String to, String dep, String arr) {
        return new Move(dayNo, from, to, "TRAIN", "KTX", "001", "D1", from + "역", "A1", to + "역", dep, arr, 160,
                59800, false, false);
    }

    private void stubSeoulBusanSeoul() {
        Map<LocalDate, ItineraryDraft.Weather> seoulWeather = Map.of(
                D1, new ItineraryDraft.Weather("서울 1일차 맑음", "sun"),
                D2, new ItineraryDraft.Weather("서울 2일차 비", "rain"),
                D3, new ItineraryDraft.Weather("서울 3일차 흐림", "cloud"));
        Map<LocalDate, ItineraryDraft.Weather> busanWeather = Map.of(
                D1, new ItineraryDraft.Weather("부산 1일차 비", "rain"),
                D2, new ItineraryDraft.Weather("부산 2일차 맑음", "sun"),
                D3, new ItineraryDraft.Weather("부산 3일차 비", "rain"));

        when(collector.collect(any(), any(), any())).thenAnswer(inv -> {
            NormalizedRequest r = inv.getArgument(0);
            if (r.region().sidoCode() == 1) {
                return new CandidatePool(seoulCands(), List.of(), List.of(), seoulWeather, List.of(), List.of());
            }
            return new CandidatePool(busanCands(), List.of(), List.of(), busanWeather, List.of(), List.of());
        });
        when(cityTransit.findAll(any())).thenReturn(List.of(
                ktx(2, "서울", "부산", "08:00", "10:40"), // openFrom = 11:10
                ktx(3, "부산", "서울", "08:30", "11:10") // openFrom = 11:40
        ));
        when(composer.compose(any(), any(), any(), any(), any())).thenAnswer(inv -> {
            NormalizedRequest r = inv.getArgument(0);
            if (r.region().sidoCode() == 1) {
                return new ItineraryComposer.Composed(List.of(
                        new ItineraryDraft.Day(1, r.start(), null, List.of(
                                item(1, 101, "서울명소1", "관광지", "10:00", 90),
                                item(2, 120, "서울점심1", "음식점", "12:00", 60),
                                item(3, 102, "서울명소2", "관광지", "14:00", 90),
                                item(4, 121, "서울저녁1", "음식점", "18:00", 60),
                                item(5, 130, "서울호텔", "숙박", "20:30", 60))),
                        new ItineraryDraft.Day(2, r.start().plusDays(1), null, List.of(
                                item(1, 103, "서울명소3", "관광지", "10:00", 90),
                                item(2, 122, "서울점심2", "음식점", "12:00", 60),
                                item(3, 104, "서울명소4", "관광지", "14:00", 90),
                                item(4, 123, "서울저녁2", "음식점", "18:00", 60)))),
                        List.of());
            }
            // 부산 1일치 (단독 1일이라 숙소가 빠져 있지만 합친 뒤 2일차이므로 부산 숙소가 붙어야 한다)
            return new ItineraryComposer.Composed(List.of(
                    new ItineraryDraft.Day(1, r.start(), null, List.of(
                            item(1, 201, "부산명소1", "관광지", "09:30", 90),
                            item(2, 220, "부산점심", "음식점", "12:00", 60),
                            item(3, 202, "부산명소2", "관광지", "14:00", 90),
                            item(4, 221, "부산저녁", "음식점", "18:00", 60)))),
                    List.of());
        });
    }

    @Test
    void 서울_부산_서울_도시일차_이동2편_도착이후시작_중복없음_숙소_날씨날짜() {
        stubSeoulBusanSeoul();
        NormalizedRequest req = new NormalizedRequest(SEOUL, D1, D3, 2, null, "보통", List.of(), null, null, List.of(),
                false, "TRANSIT", List.of(), List.of(), List.of(SEOUL, BUSAN, SEOUL));

        MultiCityPlanner.Planned planned = planner.plan(req, List.of(), s -> {
        }, null);

        // 도시·일차·제목·이동 2편
        assertThat(planned.title()).isEqualTo("서울 → 부산 → 서울 2박 3일");
        assertThat(planned.region().name()).isEqualTo("서울 → 부산 → 서울");
        assertThat(planned.dayRegions()).extracting(ItineraryDraft.Region::name).containsExactly("서울", "부산", "서울");
        assertThat(planned.moves()).hasSize(2);
        assertThat(planned.moves()).extracting(Move::dayNo).containsExactly(2, 3);
        assertThat(planned.days()).hasSize(3);

        // 모든 이동일 첫 장소 >= openFrom (2일차 11:10, 3일차 11:40)
        int day2First = ItineraryRoutePlanner.minutes(planned.days().get(1).items().getFirst().time(), 0);
        int day3First = ItineraryRoutePlanner.minutes(planned.days().get(2).items().getFirst().time(), 0);
        assertThat(day2First).isGreaterThanOrEqualTo(planned.moves().get(0).openFrom());
        assertThat(day3First).isGreaterThanOrEqualTo(planned.moves().get(1).openFrom());

        // 같은 장소 중복 없음
        List<Integer> allNos = planned.days().stream().flatMap(d -> d.items().stream())
                .map(ItineraryDraft.Item::attractionNo).toList();
        assertThat(allNos).doesNotHaveDuplicates();

        // 숙소가 그날 도시(1일차 서울호텔, 2일차 부산호텔), 마지막 날(3일차) 숙소 없음
        assertThat(planned.days().get(0).items()).anyMatch(it -> it.attractionNo() == 130);
        assertThat(planned.days().get(1).items()).anyMatch(it -> it.attractionNo() == 230);
        assertThat(planned.days().get(2).items()).noneMatch(it -> "숙박".equals(it.contentType()));

        // 날씨 날짜: 1·3일차 서울 날씨만, 2일차 부산 날씨만 (2일차 서울 비 날씨가 붙지 않음)
        assertThat(planned.days().get(0).weather().summary()).isEqualTo("서울 1일차 맑음");
        assertThat(planned.days().get(1).weather().summary()).isEqualTo("부산 2일차 맑음");
        assertThat(planned.days().get(2).weather().summary()).isEqualTo("서울 3일차 흐림");

        ArgumentCaptor<CandidatePool> judgedPools = ArgumentCaptor.forClass(CandidatePool.class);
        org.mockito.Mockito.verify(judge, org.mockito.Mockito.times(2)).judge(any(), judgedPools.capture());
        CandidatePool seoulJudgePool = judgedPools.getAllValues().stream()
                .filter(p -> p.weather().containsKey(D1)).findFirst().orElseThrow();
        assertThat(seoulJudgePool.weather().keySet()).containsExactly(D1, D3);
    }

    @Test
    void 도시_하나의_AI_실패는_그_도시만_간단모드로_만든다() {
        stubSeoulBusanSeoul();
        org.mockito.Mockito.doAnswer(inv -> {
            NormalizedRequest r = inv.getArgument(0);
            if (r.region().sidoCode() == 6) {
                throw new AiStepException("부산 AI 오류");
            }
            return new ItineraryComposer.Composed(List.of(
                    new ItineraryDraft.Day(1, r.start(), null, List.of(
                            item(1, 101, "서울명소1", "관광지", "10:00", 90),
                            item(2, 120, "서울점심1", "음식점", "12:00", 60),
                            item(3, 121, "서울저녁1", "음식점", "18:00", 60),
                            item(4, 130, "서울호텔", "숙박", "20:30", 60))),
                    new ItineraryDraft.Day(2, r.start().plusDays(1), null, List.of(
                            item(1, 103, "서울명소3", "관광지", "12:00", 90),
                            item(2, 123, "서울저녁2", "음식점", "18:00", 60)))),
                    List.of());
        }).when(composer).compose(any(), any(), any(), any(), any());

        NormalizedRequest req = new NormalizedRequest(SEOUL, D1, D3, 2, null, "보통", List.of(), null, null, List.of(),
                false, "TRANSIT", List.of(), List.of(), List.of(SEOUL, BUSAN, SEOUL));
        MultiCityPlanner.Planned planned = planner.plan(req, List.of(), s -> {
        }, null);

        assertThat(planned.mode()).isEqualTo("AI");
        assertThat(planned.days().get(1).items()).isNotEmpty();
        assertThat(planned.warnings()).anyMatch(w -> w.contains("부산") && w.contains("간단 모드"));
    }

    @Test
    void 이동일_늦은_도착이면_점심을_빼고_저녁전_볼거리를_줄이되_세계유산과_최소1곳은_남긴다() {
        Map<Integer, Candidate> byNo = Map.of(
                1, new Candidate(1, "경주 불국사 [세계유산]", 12, 35.79, 129.33, 1, "경주", 10),
                2, new Candidate(2, "보문호", 12, 35.84, 129.27, 1, "경주", 10),
                3, new Candidate(3, "동궁원", 12, 35.85, 129.28, 1, "경주", 10),
                4, new Candidate(4, "점심집", 39, 35.84, 129.27, 1, "경주", 10),
                5, new Candidate(5, "저녁집", 39, 35.84, 129.27, 1, "경주", 10));
        List<ItineraryDraft.Item> items = List.of(
                item(1, 1, "경주 불국사 [세계유산]", "관광지", "10:00", 120),
                item(2, 4, "점심집", "음식점", "12:00", 60),
                item(3, 2, "보문호", "관광지", "14:00", 120),
                item(4, 3, "동궁원", "관광지", "16:30", 120),
                item(5, 5, "저녁집", "음식점", "18:00", 60));

        // openFrom = 14:00 (>= 13:30) -> 점심 제외, 저녁이 19:30 넘지 않게 일반 볼거리부터 뺌, 세계유산 유지
        List<ItineraryDraft.Item> shifted = MultiCityPlanner.shiftAfterArrival(items, 14 * 60, byNo, "CAR", List.of());

        assertThat(shifted).noneMatch(it -> it.attractionNo() == 4); // 점심 제외
        assertThat(shifted).anyMatch(it -> it.attractionNo() == 1); // 세계유산 유지
        assertThat(ItineraryRoutePlanner.minutes(shifted.getFirst().time(), 0)).isGreaterThanOrEqualTo(14 * 60);
        ItineraryDraft.Item dinner = shifted.stream().filter(it -> it.attractionNo() == 5).findFirst().orElseThrow();
        assertThat(ItineraryRoutePlanner.minutes(dinner.time(), 0)).isLessThanOrEqualTo(19 * 60 + 30);
    }

    @Test
    void wants에_도시이름이_있으면_그_도시에만_넘긴다() {
        List<String> wants = List.of("부산 카페", "야경 볼 곳");
        assertThat(MultiCityPlanner.wantsForCity(wants, SEOUL, List.of(SEOUL, BUSAN, SEOUL)))
                .containsExactly("야경 볼 곳");
        assertThat(MultiCityPlanner.wantsForCity(wants, BUSAN, List.of(SEOUL, BUSAN, SEOUL)))
                .containsExactly("부산 카페", "야경 볼 곳");
    }
}
