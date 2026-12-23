package com.ssafy.bu0305.ai.itinerary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;

import com.ssafy.bu0305.ai.agent.DraftSummary;
import com.ssafy.bu0305.ai.chat.DraftStore;
import com.ssafy.bu0305.ai.itinerary.CandidatePool.Candidate;
import com.ssafy.bu0305.ai.itinerary.ItineraryComposer.EditOp;
import com.ssafy.bu0305.ai.itinerary.ItineraryComposer.Edits;
import com.ssafy.bu0305.ai.itinerary.ItineraryDraft.Move;
import com.ssafy.bu0305.ai.itinerary.ItineraryPipeline.PipelineResult;
import com.ssafy.bu0305.ai.itinerary.RegionScope.Kind;
import com.ssafy.bu0305.ai.tool.AiToolSupport;
import com.ssafy.bu0305.ai.tool.ItineraryTool;
import com.ssafy.bu0305.model.dto.Sido;
import com.ssafy.bu0305.model.mapper.AttractionMapper;
import com.ssafy.bu0305.model.mapper.RegionMapper;
import com.ssafy.bu0305.model.service.PopularRegionService;

/** U5 여러 도시 고치기 + U6 요약/도구 출력 테스트 */
class MultiCityEditTest {

    private static final ZoneId SEOUL_ZONE = ZoneId.of("Asia/Seoul");
    private static final LocalDate D1 = LocalDate.of(2026, 12, 10);
    private static final LocalDate D2 = D1.plusDays(1);
    private static final LocalDate D3 = D1.plusDays(2);
    private static final RegionScope SEOUL = new RegionScope(1, null, "서울", Kind.METRO_CITY);
    private static final RegionScope BUSAN = new RegionScope(6, null, "부산", Kind.METRO_CITY);

    RequestNormalizer normalizer;
    CandidateCollector collector;
    IssueJudge judge;
    ItineraryComposer composer;
    SimpleComposer simpleComposer;
    ItineraryRoutePlanner routePlanner;
    DraftValidator validator;
    CityTransit cityTransit;
    MultiCityPlanner multiCityPlanner;
    DraftStore store;
    PopularRegionService popularRegionService;
    Clock clock;
    ItineraryPipeline pipeline;

    @BeforeEach
    void setUp() {
        RegionMapper regionMapper = mock(RegionMapper.class);
        when(regionMapper.selectSidos()).thenReturn(List.of(sido(1, "서울"), sido(6, "부산")));
        when(regionMapper.selectGuguns(1)).thenReturn(List.of());
        when(regionMapper.selectGuguns(6)).thenReturn(List.of());
        clock = Clock.fixed(LocalDate.of(2026, 12, 1).atTime(9, 0).atZone(SEOUL_ZONE).toInstant(), SEOUL_ZONE);
        normalizer = new RequestNormalizer(regionMapper, clock);
        collector = mock(CandidateCollector.class);
        judge = mock(IssueJudge.class);
        composer = mock(ItineraryComposer.class);
        simpleComposer = new SimpleComposer();
        routePlanner = new ItineraryRoutePlanner(mock(AttractionMapper.class));
        validator = new DraftValidator();
        cityTransit = mock(CityTransit.class);
        multiCityPlanner = new MultiCityPlanner(collector, judge, composer, simpleComposer, routePlanner, validator,
                cityTransit, Runnable::run);
        store = mock(DraftStore.class);
        popularRegionService = mock(PopularRegionService.class);
        pipeline = new ItineraryPipeline(normalizer, collector, judge, composer, simpleComposer, routePlanner, validator,
                clock, popularRegionService, multiCityPlanner);

        when(judge.judge(any(), any())).thenReturn(List.of());
        when(cityTransit.coords(SEOUL)).thenReturn(new double[] { 37.5665, 126.9780 });
        when(cityTransit.coords(BUSAN)).thenReturn(new double[] { 35.1796, 129.0756 });
        when(collector.restaurantsNear(any(), any())).thenReturn(List.of());
    }

    private static Sido sido(int code, String name) {
        Sido s = new Sido();
        s.setSidoCode(code);
        s.setSidoName(name);
        return s;
    }

    private static ItineraryDraft.Item item(int seq, int no, String name, String type, String time, int stay, double lat,
            double lng) {
        return new ItineraryDraft.Item(seq, no, name, type, time, stay, "좋아요", null, lat, lng, false);
    }

    private static Move move(int dayNo, String from, String to, String dep, String arr) {
        return new Move(dayNo, from, to, "TRAIN", "KTX", "001", "D", from + "역", "A", to + "역", dep, arr, 160, 59800,
                false, false);
    }

    private static CandidatePool seoulPool() {
        return new CandidatePool(List.of(
                new Candidate(101, "경복궁", 12, 37.579, 126.977, 1, "서울", 100),
                new Candidate(102, "북촌한옥마을", 12, 37.582, 126.983, 1, "서울", 95),
                new Candidate(103, "남산타워", 12, 37.551, 126.988, 1, "서울", 90),
                new Candidate(104, "창덕궁", 12, 37.579, 126.991, 1, "서울", 88),
                new Candidate(105, "덕수궁", 12, 37.565, 126.975, 1, "서울", 85),
                new Candidate(106, "광화문", 12, 37.576, 126.976, 1, "서울", 84),
                new Candidate(120, "서울한식당", 39, 37.577, 126.978, 1, "서울", 80),
                new Candidate(121, "서울저녁집", 39, 37.578, 126.979, 1, "서울", 79),
                new Candidate(130, "서울호텔", 32, 37.575, 126.980, 1, "서울", 75)),
                List.of(), List.of(), Map.of(), List.of(), List.of());
    }

    private static CandidatePool busanPool() {
        return new CandidatePool(List.of(
                new Candidate(201, "해운대", 12, 35.158, 129.160, 2, "부산", 100),
                new Candidate(202, "광안리", 12, 35.153, 129.118, 2, "부산", 95),
                new Candidate(203, "감천문화마을", 12, 35.097, 129.010, 2, "부산", 90),
                new Candidate(204, "태종대", 12, 35.051, 129.087, 2, "부산", 85),
                new Candidate(205, "송도해변", 12, 35.075, 129.017, 2, "부산", 80),
                new Candidate(220, "부산밀면집", 39, 35.159, 129.161, 2, "부산", 88),
                new Candidate(221, "부산돼지국밥", 39, 35.154, 129.119, 2, "부산", 87),
                new Candidate(230, "부산호텔", 32, 35.157, 129.158, 2, "부산", 85)),
                List.of(), List.of(), Map.of(), List.of(), List.of());
    }

    private static ItineraryDraft multiCityBase() {
        ItineraryDraft.Region s = new ItineraryDraft.Region(1, null, "서울");
        ItineraryDraft.Region b = new ItineraryDraft.Region(6, null, "부산");
        return new ItineraryDraft("base1", "c1", "서울 → 부산 → 서울 2박 3일",
                new ItineraryDraft.Region(1, null, "서울 → 부산 → 서울"), D1, D3, 2, List.of(), "AI",
                List.of(
                        new ItineraryDraft.Day(1, D1, null, List.of(
                                item(1, 101, "경복궁", "관광지", "10:00", 90, 37.579, 126.977),
                                item(2, 120, "서울한식당", "음식점", "12:00", 60, 37.577, 126.978),
                                item(3, 130, "서울호텔", "숙박", "20:30", 60, 37.575, 126.980))),
                        new ItineraryDraft.Day(2, D2, null, List.of(
                                item(1, 201, "해운대", "관광지", "11:10", 90, 35.158, 129.160),
                                item(2, 220, "부산밀면집", "음식점", "12:55", 60, 35.159, 129.161),
                                item(3, 202, "광안리", "관광지", "14:10", 90, 35.153, 129.118),
                                item(4, 203, "감천문화마을", "관광지", "16:00", 90, 35.097, 129.010),
                                item(5, 221, "부산돼지국밥", "음식점", "18:00", 60, 35.154, 129.119),
                                item(6, 230, "부산호텔", "숙박", "20:30", 60, 35.157, 129.158))),
                        new ItineraryDraft.Day(3, D3, null, List.of(
                                item(1, 102, "북촌한옥마을", "관광지", "11:40", 90, 37.582, 126.983),
                                item(2, 121, "서울저녁집", "음식점", "18:00", 60, 37.578, 126.979)))),
                List.of(), List.of(), LocalDateTime.of(2026, 12, 1, 9, 0), false, null, "보통", "TRANSIT", List.of(),
                List.of(), null, List.of(s, b, s),
                List.of(move(2, "서울", "부산", "08:00", "10:40"), move(3, "부산", "서울", "08:30", "11:10")));
    }

    @Test
    void 둘째날은_부산으로_바꾸면_1_3일차_장소는_그대로이고_이동편과_3일차_시각이_맞춰진다() {
        ItineraryDraft seoul3Days = new ItineraryDraft("s3", "c1", "서울 2박 3일",
                new ItineraryDraft.Region(1, null, "서울"), D1, D3, 2, List.of(), "AI",
                List.of(
                        new ItineraryDraft.Day(1, D1, null, List.of(
                                item(1, 101, "경복궁", "관광지", "10:00", 90, 37.579, 126.977),
                                item(2, 120, "서울한식당", "음식점", "18:00", 60, 37.577, 126.978),
                                item(3, 130, "서울호텔", "숙박", "20:30", 60, 37.575, 126.980))),
                        new ItineraryDraft.Day(2, D2, null, List.of(
                                item(1, 102, "북촌한옥마을", "관광지", "10:00", 90, 37.582, 126.983))),
                        new ItineraryDraft.Day(3, D3, null, List.of(
                                item(1, 103, "남산타워", "관광지", "10:00", 60, 37.551, 126.988),
                                item(2, 121, "서울저녁집", "음식점", "18:00", 60, 37.578, 126.979)))),
                List.of(), List.of(), LocalDateTime.of(2026, 12, 1, 9, 0), false, null, "보통", "TRANSIT", List.of(),
                List.of(), null);
        when(store.find("s3")).thenReturn(Optional.of(seoul3Days));
        when(collector.collect(any(), any(), any())).thenAnswer(inv -> {
            NormalizedRequest r = inv.getArgument(0);
            return r.region().sidoCode() == 6 ? busanPool() : seoulPool();
        });
        when(cityTransit.findAll(any())).thenReturn(List.of(
                move(2, "서울", "부산", "08:00", "10:40"), // openFrom = 11:10
                move(3, "부산", "서울", "08:30", "11:10") // openFrom = 11:40
        ));
        when(composer.compose(any(), any(), any(), any(), any())).thenReturn(new ItineraryComposer.Composed(List.of(
                new ItineraryDraft.Day(1, D2, null, List.of(
                        item(1, 201, "해운대", "관광지", "11:30", 90, 35.158, 129.160),
                        item(2, 220, "부산밀면집", "음식점", "13:15", 60, 35.159, 129.161),
                        item(3, 221, "부산돼지국밥", "음식점", "18:00", 60, 35.154, 129.119)))),
                List.of()));

        // dayRegions 없이 region="부산" + "둘째날은 부산으로 바꿔줘"
        ItineraryRequest req = new ItineraryRequest("부산", null, null, null, null, null, "s3", "둘째날은 부산으로 바꿔줘", null,
                null);
        PipelineResult result = pipeline.run(req, "c1", store, s -> {
        }, "둘째날은 부산으로 바꿔줘");

        assertThat(result).isInstanceOf(PipelineResult.Done.class);
        ItineraryDraft updated = ((PipelineResult.Done) result).draft();
        assertThat(updated.multiCity()).isTrue();
        assertThat(updated.moves()).hasSize(2);
        // 1일차·3일차 장소가 그대로 남는다
        assertThat(updated.days().get(0).items()).extracting(ItineraryDraft.Item::attractionNo)
                .containsExactly(101, 120, 130);
        assertThat(updated.days().get(2).items()).extracting(ItineraryDraft.Item::attractionNo)
                .containsExactly(103, 121);
        // 3일차는 이동하는 날이 되어 openFrom(11:40) 이후로 밀린다
        assertThat(ItineraryRoutePlanner.minutes(updated.days().get(2).items().getFirst().time(), 0))
                .isGreaterThanOrEqualTo(11 * 60 + 40);
        // 인기 지역은 서울·부산 각각 1번씩만 기록
        verify(popularRegionService, times(1)).record(1, null, PopularRegionService.AI, null);
        verify(popularRegionService, times(1)).record(6, null, PopularRegionService.AI, null);
    }

    @Test
    void 널널하게가_이동시각_openFrom을_침범하지_않는다() {
        ItineraryDraft base = multiCityBase();
        when(store.find("base1")).thenReturn(Optional.of(base));
        when(collector.collect(any(), any(), any())).thenAnswer(inv -> {
            NormalizedRequest r = inv.getArgument(0);
            return r.region().sidoCode() == 6 ? busanPool() : seoulPool();
        });
        when(composer.edit(any(), any(), any(), any())).thenReturn(new Edits(List.of(), List.of(2), List.of(), List.of(201)));

        PipelineResult result = pipeline.run(
                new ItineraryRequest(null, null, null, null, null, null, "base1", "2일차 널널하게", null, null),
                "c1", store, s -> {
                }, "2일차 널널하게");

        assertThat(result).isInstanceOf(PipelineResult.Done.class);
        ItineraryDraft updated = ((PipelineResult.Done) result).draft();
        // 이동편은 다시 찾지 않음
        verify(cityTransit, never()).findAll(any());
        // 2일차 첫 장소는 여전히 11:10(openFrom) 이상이고 방문 수가 줄었다
        assertThat(ItineraryRoutePlanner.minutes(updated.days().get(1).items().getFirst().time(), 0))
                .isGreaterThanOrEqualTo(11 * 60 + 10);
        assertThat(updated.days().get(1).items().size()).isLessThan(base.days().get(1).items().size());
    }

    @Test
    void 먼_후보는_거절하고_기존_한도시_초안에는_적용하지_않는다() {
        ItineraryDraft base = multiCityBase();
        CandidatePool merged = new CandidatePool(
                java.util.stream.Stream.concat(seoulPool().attractions().stream(), java.util.stream.Stream.of(new Candidate(299, "해운대", 12, 35.1587, 129.1604, 1, "부산", 0)))
                        .toList(),
                List.of(), List.of(), Map.of(), List.of(), List.of());
        NormalizedRequest multiReq = new NormalizedRequest(SEOUL, D1, D3, 2, null, "보통", List.of(), "base1",
                "1일차에 해운대 넣어줘", List.of(), false, "TRANSIT", List.of(), List.of(), List.of(SEOUL, BUSAN, SEOUL));

        // 여러 도시: 60km 제한 활성화 -> 1일차(서울)에 해운대(부산, ~325km) 추가 거절
        DraftEditor multiEditor = new DraftEditor(base.days(), merged, EditNote.of("1일차에 해운대 넣어줘", 3), multiReq,
                List.of()).maxCityKm(60.0);
        multiEditor.apply(List.of(new EditOp("ADD", 1, null, 299, null, "15:00", 60, false, "추가")), List.of(), true);
        assertThat(multiEditor.result(D1).get(0).items()).noneMatch(it -> it.attractionNo() == 299);
        assertThat(multiEditor.warnings()).anyMatch(w -> w.contains("너무 멀어"));

        // 한 도시: maxCityKm 미적용 -> 거리 때문에 막지 않는다(이동 시간이 모자라면 기존처럼 못 넣는다)
        DraftEditor singleEditor = new DraftEditor(List.of(base.days().get(0)), merged, EditNote.of("1일차에 해운대 넣어줘", 1),
                multiReq, List.of());
        singleEditor.apply(List.of(new EditOp("ADD", 1, null, 299, null, "15:00", 60, false, "추가")), List.of(), true);
        assertThat(singleEditor.warnings()).noneMatch(w -> w.contains("너무 멀어"));
    }

    @Test
    void 이미_있는_이동편을_부탁해_바뀐것이_없으면_이미_들어있다고_알린다() {
        ItineraryDraft base = multiCityBase();
        when(store.find("base1")).thenReturn(Optional.of(base));
        when(collector.collect(any(), any(), any())).thenAnswer(inv -> {
            NormalizedRequest r = inv.getArgument(0);
            return r.region().sidoCode() == 6 ? busanPool() : seoulPool();
        });
        when(composer.edit(any(), any(), any(), any())).thenReturn(new Edits(List.of(), List.of(), List.of()));

        PipelineResult result = pipeline.run(
                new ItineraryRequest(null, null, null, null, null, null, "base1", "왔다갔다 하는 거도 넣어줘", null, null),
                "c1", store, s -> {
                }, "왔다갔다 하는 거도 넣어줘");

        assertThat(result).isInstanceOf(PipelineResult.Rejected.class);
        assertThat(((PipelineResult.Rejected) result).message())
                .contains("이미 들어 있어요", "2일차 서울→부산", "3일차 부산→서울");
    }

    @Test
    void 일수를_늘리면_마지막_도시로_줄이면_이동편을_다시_맞춘다() {
        ItineraryDraft base = multiCityBase();
        when(store.find("base1")).thenReturn(Optional.of(base));
        when(collector.collect(any(), any(), any())).thenAnswer(inv -> {
            NormalizedRequest r = inv.getArgument(0);
            return r.region().sidoCode() == 6 ? busanPool() : seoulPool();
        });
        when(composer.edit(any(), any(), any(), any())).thenReturn(new Edits(List.of(), List.of(), List.of()));

        // 늘리기 (2박 3일 → 3박 4일): 4일차는 마지막 도시(서울), 기존 이동편 재사용
        PipelineResult longer = pipeline.run(
                new ItineraryRequest(null, null, null, null, null, null, "base1", "하루 더 늘려줘", null, 3),
                "c1", store, s -> {
                }, "하루 더 늘려줘");
        assertThat(longer).isInstanceOf(PipelineResult.Done.class);
        ItineraryDraft longerDraft = ((PipelineResult.Done) longer).draft();
        assertThat(longerDraft.days()).hasSize(4);
        assertThat(longerDraft.dayRegions()).extracting(ItineraryDraft.Region::name)
                .containsExactly("서울", "부산", "서울", "서울");
        assertThat(longerDraft.moves()).hasSize(2);
        verify(cityTransit, never()).findAll(any());

        // 줄이기 (2박 3일 → 1박 2일): 3일차 제거 -> 2일차 서울→부산만 남고 재사용
        PipelineResult shorter = pipeline.run(
                new ItineraryRequest(null, null, null, null, null, null, "base1", "하루 줄여줘", null, 1),
                "c1", store, s -> {
                }, "하루 줄여줘");
        assertThat(shorter).isInstanceOf(PipelineResult.Done.class);
        ItineraryDraft shorterDraft = ((PipelineResult.Done) shorter).draft();
        assertThat(shorterDraft.days()).hasSize(2);
        assertThat(shorterDraft.dayRegions()).extracting(ItineraryDraft.Region::name).containsExactly("서울", "부산");
        assertThat(shorterDraft.moves()).hasSize(1);
        assertThat(shorterDraft.moves().getFirst().dayNo()).isEqualTo(2);
        verify(cityTransit, never()).findAll(any());
    }

    @Test
    void Spoken은_새_도시나_오가는_말이_있을_때만_dayRegions를_믿는다() {
        ItineraryDraft base = multiCityBase();
        ItineraryRequest withDays = new ItineraryRequest(null, null, null, null, null, null, "base1", "메모", null, null,
                null, null, null, null, List.of("부산", "부산"));

        assertThat(Spoken.only(withDays, base, "2일차 널널하게 해줘").dayRegions()).isNull();
        assertThat(Spoken.only(withDays, base, "왔다갔다 하는 거도 넣어줘").dayRegions()).containsExactly("부산", "부산");
    }

    @Test
    void DraftSummary와_ItineraryTool이_여러도시_이동편을_형식에_맞게_알린다() {
        ItineraryDraft base = multiCityBase();
        String summary = DraftSummary.of(base);
        assertThat(summary).contains("1일차(서울)", "2일차(부산, 08:00 KTX)", "3일차(서울, 08:30 KTX)");

        ItineraryDraft withRefAndEst = new ItineraryDraft("d2", "c1", "서울 → 부산 → 서울 2박 3일",
                new ItineraryDraft.Region(1, null, "서울 → 부산 → 서울"), null, null, 2, List.of(), "AI",
                base.days(), List.of(), List.of(), null, true, null, "보통", "TRANSIT", List.of(), List.of(), null,
                base.dayRegions(),
                List.of(
                        new Move(2, "서울", "부산", "TRAIN", "KTX", "001", "D1", "서울역", "A1", "부산역", "08:00", "10:40",
                                160, 59800, false, true),
                        new Move(3, "부산", "서울", "TRANSIT", null, null, null, null, null, null, null, null, 180, null,
                                true, false)));
        ItineraryPipeline mockPipe = mock(ItineraryPipeline.class);
        when(mockPipe.run(any(), any(), any(), any(), any())).thenReturn(new PipelineResult.Done(withRefAndEst));
        ItineraryTool tool = new ItineraryTool(mockPipe);
        ToolContext ctx = new ToolContext(Map.of(AiToolSupport.DRAFTS, mock(DraftStore.class),
                AiToolSupport.CONVERSATION_ID, "c1"));

        String out = tool.planItinerary(new ItineraryRequest(null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, List.of("서울", "부산", "서울")), ctx);

        assertThat(out).contains(
                "도시 이동: 2일차 서울→부산 KTX 08:00 서울역 출발 → 10:40 부산역 도착(2시간 40분, 59,800원, 참고 시간표)",
                "3일차 부산→서울 약 3시간(어림값, 시간표는 확인 필요)",
                "예매 전에 실제 시간표를 확인하라고 말하세요");
    }
}
