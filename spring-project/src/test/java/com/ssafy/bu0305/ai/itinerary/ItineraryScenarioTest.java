package com.ssafy.bu0305.ai.itinerary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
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
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;

import com.ssafy.bu0305.ai.chat.SessionDraftStore;
import com.ssafy.bu0305.ai.itinerary.CandidatePool.Candidate;
import com.ssafy.bu0305.ai.itinerary.ItineraryComposer.EditOp;
import com.ssafy.bu0305.ai.itinerary.ItineraryComposer.Edits;
import com.ssafy.bu0305.ai.itinerary.ItineraryPipeline.PipelineResult;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.mapper.AttractionMapper;
import com.ssafy.bu0305.model.mapper.BoardMapper;
import com.ssafy.bu0305.model.mapper.HotplaceMapper;
import com.ssafy.bu0305.model.mapper.NewsMapper;
import com.ssafy.bu0305.model.mapper.RegionMapper;
import com.ssafy.bu0305.model.service.PopularRegionService;
import com.ssafy.bu0305.model.service.WeatherService;

/**
 * 로컬 DB 필요 : 실제 대화에서 틀렸던 일정 요청을 그대로 재현한다.
 * AI 는 모의 객체이고, 일부러 부탁하지 않은 편집까지 돌려주게 해서 코드가 막는지 본다.
 */
@SpringBootTest(properties = "enjoytrip.news.auto-crawl=false")
class ItineraryScenarioTest {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 1);
    private static final int FOOD = 39;

    @Autowired
    AttractionMapper attractions;
    @Autowired
    RegionMapper regions;
    @Autowired
    HotplaceMapper hotplaces;
    @Autowired
    BoardMapper boards;
    @Autowired
    NewsMapper news;

    ItineraryComposer ai = mock(ItineraryComposer.class);
    PopularRegionService popular = mock(PopularRegionService.class);
    SessionDraftStore store = new SessionDraftStore(new MockHttpSession());
    ItineraryPipeline pipeline;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        assumeTrue(jdbc.queryForObject("SELECT COUNT(*) FROM attractions", Integer.class) > 40_000,
                "전체 관광지 자료가 있어야 볼 수 있는 테스트");
        Clock clock = Clock.fixed(TODAY.atTime(9, 0).atZone(SEOUL).toInstant(), SEOUL);
        IssueJudge judge = mock(IssueJudge.class);
        when(judge.judge(any(), any())).thenReturn(List.of());
        pipeline = new ItineraryPipeline(new RequestNormalizer(regions, clock),
                new CandidateCollector(attractions, hotplaces, boards, news, mock(WeatherService.class), clock), judge, ai,
                new SimpleComposer(), new ItineraryRoutePlanner(attractions), new DraftValidator(), clock, popular);
    }

    // ---------- 도우미 ----------

    private Attraction place(int sido, Integer gugun, String title) {
        return attractions.selectByTitleKeyword(sido, title, 20).stream()
                .filter(a -> gugun == null || gugun.equals(a.getSiGunGuCode())).findFirst()
                .orElseThrow(() -> new IllegalStateException(title + " 자료가 없어요"));
    }

    private static ItineraryDraft.Item item(int seq, Attraction a, String time, int stay) {
        return new ItineraryDraft.Item(seq, a.getNo(), a.getTitle(), ContentTypeLabel.of(a.getContentTypeId()), time, stay,
                "이유예요", null, a.getLatitude(), a.getLongitude(), false);
    }

    private List<Attraction> of(int sido, int gugun, int type, int n) {
        return attractions.selectPopularCandidates(sido, gugun, List.of(type), 200, 1).stream()
                .filter(CandidateCollector::hasPosition)
                .filter(a -> !ItineraryRoutePlanner.isDessertOrCafe(a.getTitle())
                        && !FoodAvoid.blocks(List.of("해산물"), a.getTitle(), type))
                .limit(n).toList();
    }

    private ItineraryDraft save(ItineraryDraft.Region region, LocalDate start, int people, String companions, String style,
            List<List<ItineraryDraft.Item>> days) {
        List<ItineraryDraft.Day> out = new ArrayList<>();
        for (int i = 0; i < days.size(); i++) {
            out.add(new ItineraryDraft.Day(i + 1, start == null ? null : start.plusDays(i), null, days.get(i)));
        }
        ItineraryDraft d = new ItineraryDraft("base", "c1", region.name(), region, start,
                start == null ? null : start.plusDays(days.size() - 1), people, List.of(), "AI", out, List.of(), List.of(),
                LocalDateTime.of(2026, 12, 1, 8, 0), start == null, companions, style, "CAR", List.of(), List.of(), null);
        store.save(d);
        return d;
    }

    private static ItineraryRequest edit(String region, Integer people, String note, List<String> wants, List<String> avoid) {
        return new ItineraryRequest(region, null, null, people, null, null, "base", note, null, null, null, wants, avoid,
                null);
    }

    private ItineraryDraft run(ItineraryRequest r) {
        PipelineResult result = pipeline.run(r, "c1", store, s -> {
        });
        assertThat(result).isInstanceOf(PipelineResult.Done.class);
        return ((PipelineResult.Done) result).draft();
    }

    private void aiEdits(List<Integer> relax, EditOp... ops) {
        when(ai.edit(any(), any(), any(), any())).thenReturn(new Edits(List.of(ops), relax, List.of()));
    }

    /** 새 일정에서 AI 가 후보 중 keep 에 맞는 곳만 쓰는 상황 */
    private void aiComposesOnly(Predicate<Candidate> keep) {
        when(ai.compose(any(), any(), any(), any(), any())).thenAnswer(inv -> {
            NormalizedRequest req = inv.getArgument(0);
            CandidatePool pool = inv.getArgument(1);
            return new ItineraryComposer.Composed(new SimpleComposer().compose(req,
                    new CandidatePool(pool.attractions().stream().filter(keep).toList(), List.of(), List.of(),
                            pool.weather(), List.of(), List.of())), List.of());
        });
    }

    private static List<Integer> nos(ItineraryDraft.Day d) {
        return d.items().stream().map(ItineraryDraft.Item::attractionNo).toList();
    }

    private static long visits(ItineraryDraft.Day d) {
        return d.items().stream().filter(it -> !"숙박".equals(it.contentType())).count();
    }

    private ItineraryDraft busanAlone() {
        List<Attraction> s = of(6, 16, 12, 9);
        List<Attraction> f = of(6, 16, FOOD, 4);
        return save(new ItineraryDraft.Region(6, null, "부산"), null, 1, "혼자", "바다", List.of(
                List.of(item(1, s.get(0), "10:00", 90), item(2, f.get(0), "12:00", 60), item(3, s.get(1), "14:00", 90),
                        item(4, f.get(1), "18:00", 60)),
                List.of(item(1, s.get(2), "10:00", 60), item(2, f.get(2), "12:00", 60), item(3, s.get(3), "13:30", 60),
                        item(4, s.get(4), "15:00", 60), item(5, s.get(5), "16:30", 60), item(6, f.get(3), "18:00", 60))));
    }

    // ---------- 1. 널널하게 ----------

    @Test
    void 둘째날_널널하게_인원은_그대로이고_둘째날만_두_곳_이상_준다() {
        ItineraryDraft base = busanAlone();
        // AI 는 인원을 2명으로 넣고, 한 곳만 빼면서 첫날까지 건드린다
        aiEdits(List.of(), new EditOp("REMOVE", 2, nos(base.days().get(1)).get(4), null, null, null, null, null, null),
                new EditOp("REMOVE", 1, nos(base.days().get(0)).get(0), null, null, null, null, null, null));

        ItineraryDraft d = run(edit("부산", 2, "둘째날 너무 빡센데 좀 널널하게", null, null));

        assertThat(d.people()).isEqualTo(1);
        assertThat(d.companions()).isEqualTo("혼자");
        assertThat(d.style()).isEqualTo("바다");
        assertThat(d.undated()).isTrue();
        assertThat(d.assumptions()).noneMatch(a -> a.contains("명으로 가정"));
        assertThat(d.days().get(0).items()).isEqualTo(base.days().get(0).items());
        assertThat(visits(d.days().get(1))).isEqualTo(4);
        // 남은 곳은 원래 있던 곳이고 시각도 그대로다. 식사는 남는다
        assertThat(base.days().get(1).items()).extracting(ItineraryDraft.Item::time, ItineraryDraft.Item::name)
                .containsAll(d.days().get(1).items().stream()
                        .map(it -> org.assertj.core.groups.Tuple.tuple(it.time(), it.name())).toList());
        assertThat(d.days().get(1).items()).filteredOn(it -> "음식점".equals(it.contentType())).hasSize(2);
        assertThat(store.find("base")).contains(base); // 기존 초안은 건드리지 않는다
    }

    // ---------- 2. 첫날 저녁 ----------

    @Test
    void 첫날_저녁_먹을_데를_넣어도_원래_있던_곳은_하나도_사라지지_않는다() {
        Attraction hwang = place(35, 2, "황리단길");
        Attraction bridge = place(35, 2, "월정교");
        Attraction palace = place(35, 2, "동궁과 월지");
        List<Attraction> s = of(35, 2, 12, 12).stream()
                .filter(a -> !List.of(hwang.getNo(), bridge.getNo(), palace.getNo()).contains(a.getNo())).toList();
        List<Attraction> f = of(35, 2, FOOD, 4);
        ItineraryDraft base = save(new ItineraryDraft.Region(35, 2, "경상북도 경주시"), TODAY.plusDays(20), 2, "연인", "보통",
                List.of(List.of(item(1, hwang, "10:00", 90), item(2, f.get(0), "12:00", 60), item(3, bridge, "14:00", 90),
                        item(4, palace, "19:30", 60)),
                        List.of(item(1, s.get(0), "10:00", 90), item(2, f.get(1), "12:00", 60), item(3, s.get(1), "14:00", 90)),
                        List.of(item(1, s.get(2), "10:00", 90), item(2, f.get(2), "12:00", 60))));
        // AI 가 저녁을 넣으면서 원래 있던 곳을 빼려고 한다
        aiEdits(List.of(1), new EditOp("REMOVE", 1, hwang.getNo(), null, null, null, null, null, null),
                new EditOp("REPLACE", 1, palace.getNo(), s.get(5).getNo(), null, null, null, null, null),
                new EditOp("REMOVE", 2, s.get(0).getNo(), null, null, null, null, null, null),
                new EditOp("ADD", 1, null, f.get(3).getNo(), null, "18:00", 60, false, "저녁이에요"));

        ItineraryDraft d = run(edit("경북 경주시", 2, "첫날 저녁에 먹을 데도 넣어줘", List.of("저녁 먹을 데"), null));

        assertThat(nos(d.days().get(0))).contains(hwang.getNo(), bridge.getNo(), palace.getNo(), f.get(0).getNo())
                .hasSize(5);
        assertThat(d.days().get(0).items()).filteredOn(it -> "음식점".equals(it.contentType()) && it.time().compareTo("17:00") >= 0)
                .hasSize(1);
        assertThat(d.days().subList(1, 3)).isEqualTo(base.days().subList(1, 3));
        assertThat(d.startDate()).isEqualTo(base.startDate());
        assertThat(d.endDate()).isEqualTo(base.endDate());
    }

    @Test
    void AI가_아무것도_넣지_않아도_부탁한_저녁은_코드가_첫날에_넣는다() {
        List<Attraction> s = of(35, 2, 12, 4);
        ItineraryDraft base = save(new ItineraryDraft.Region(35, 2, "경상북도 경주시"), null, 2, null, "보통",
                List.of(List.of(item(1, s.get(0), "10:00", 90), item(2, s.get(1), "14:00", 90)),
                        List.of(item(1, s.get(2), "10:00", 90))));
        aiEdits(List.of());

        // wants 를 빠뜨리고 초안 번호도 틀리게 넘긴 경우
        ItineraryDraft d = run(new ItineraryRequest("경북 경주시", null, null, null, null, null, "wrong-id",
                "첫날 저녁에 먹을 데도 넣어줘", null, null));

        assertThat(d.days().get(0).items()).hasSize(3).last()
                .satisfies(it -> {
                    assertThat(it.contentType()).isEqualTo("음식점");
                    assertThat(it.time()).isEqualTo("18:00");
                });
        assertThat(d.days().get(1)).isEqualTo(base.days().get(1));
    }

    // ---------- 3. 해산물 빼기 ----------

    @Test
    void 해산물을_빼면_해산물집만_가까운_다른_식당으로_바뀐다() {
        List<Attraction> s = of(37, 12, 12, 4);
        List<Attraction> f = of(37, 12, FOOD, 2);
        Attraction fish = attractions.selectPopularCandidates(37, 12, List.of(FOOD), 1000, 1).stream()
                .filter(a -> FoodAvoid.blocks(List.of("해산물"), a.getTitle(), FOOD)).findFirst().orElseThrow();
        ItineraryDraft base = save(new ItineraryDraft.Region(37, 12, "전북특별자치도 전주시"), null, 3, "친구들", "보통",
                List.of(List.of(item(1, s.get(0), "10:00", 90), item(2, fish, "12:00", 60), item(3, s.get(1), "14:00", 90),
                        item(4, f.get(0), "18:00", 60)),
                        List.of(item(1, s.get(2), "10:00", 90), item(2, f.get(1), "12:00", 60))));
        aiEdits(List.of());

        ItineraryDraft d = run(edit("전북 전주시", null, "해산물은 빼줘 한 명이 못 먹어", null, List.of("해산물")));

        assertThat(d.people()).isEqualTo(3);
        assertThat(d.avoid()).containsExactly("해산물");
        assertThat(d.days()).flatExtracting(ItineraryDraft.Day::items)
                .noneMatch(it -> FoodAvoid.blocks(List.of("해산물"), it.name(), FOOD));
        ItineraryDraft.Item swapped = d.days().get(0).items().get(1);
        assertThat(swapped.contentType()).isEqualTo("음식점");
        assertThat(swapped.time()).isEqualTo("12:00");
        assertThat(d.days().get(0).items()).hasSize(4);
        assertThat(d.days().get(1)).isEqualTo(base.days().get(1));
    }

    @Test
    void 해산물집이_원래_없어도_뺄_음식을_기억하고_그렇다고_알린다() {
        ItineraryDraft base = busanAlone();
        aiEdits(List.of());

        PipelineResult r = pipeline.run(edit("부산", null, "해산물은 빼줘 한 명이 못 먹어", null, null), "c1", store, x -> {
        });

        PipelineResult.Done done = (PipelineResult.Done) r;
        assertThat(done.draft().avoid()).containsExactly("해산물"); // avoid 를 빠뜨려도 고칠 내용에서 읽는다
        assertThat(done.draft().days()).isEqualTo(base.days());
        assertThat(done.changes()).isEqualTo("빼는 음식 해산물 (이름으로 보아 해당하는 식당은 원래 없었어요)");
    }

    // ---------- 4. 애월 카페 ----------

    @Test
    void 애월_카페를_넣으면_날짜와_인원은_그대로이고_애월에_있는_카페가_들어간다() {
        List<Attraction> s = of(39, 4, 12, 3); // 제주시
        ItineraryDraft base = save(new ItineraryDraft.Region(39, null, "제주도"), LocalDate.of(2027, 1, 16), 4, "가족", "보통",
                List.of(List.of(item(1, s.get(0), "10:00", 90)), List.of(item(1, s.get(1), "10:00", 90)),
                        List.of(item(1, s.get(2), "10:00", 90))));
        aiEdits(List.of());

        ItineraryDraft d = run(edit("제주", null, "거기에 애월 카페 하나 넣어줘", List.of("애월 카페"), null));

        assertThat(d.startDate()).isEqualTo("2027-01-16");
        assertThat(d.endDate()).isEqualTo("2027-01-18");
        assertThat(d.people()).isEqualTo(4);
        List<ItineraryDraft.Item> added = d.days().stream().flatMap(x -> x.items().stream())
                .filter(it -> s.stream().noneMatch(a -> a.getNo() == it.attractionNo())).toList();
        assertThat(added).hasSize(1);
        assertThat(ItineraryRoutePlanner.isDessertOrCafe(added.getFirst().name())).isTrue();
        Attraction cafe = attractions.selectByNo(added.getFirst().attractionNo());
        assertThat(cafe.getAddr1() + cafe.getTitle()).contains("애월");
        assertThat(base.days()).flatExtracting(ItineraryDraft.Day::items).allSatisfy(it -> assertThat(d.days())
                .flatExtracting(ItineraryDraft.Day::items).contains(it));
        // AI 후보에도 애월 카페가 들어간다
        var pool = org.mockito.ArgumentCaptor.forClass(CandidatePool.class);
        verify(ai).edit(any(), pool.capture(), any(), any());
        assertThat(pool.getValue().wants().get("애월 카페")).isNotEmpty();
    }

    @Test
    void 자료에_없는_종류는_넣은_척하지_않고_알린다() {
        busanAlone();
        aiEdits(List.of());

        PipelineResult r = pipeline.run(edit("부산", null, "없는동 카페 넣어줘", List.of("없는동 카페"), null), "c1", store,
                x -> {
                });

        assertThat(r).isInstanceOf(PipelineResult.Rejected.class);
        assertThat(((PipelineResult.Rejected) r).message()).contains("'없는동 카페'은(는) 여행지 자료에서 찾지 못했어요", "그대로");
    }

    @Test
    void 하루가_꽉_차도_먼_카페는_그날의_첫_장소로_들어가고_다른_날은_그대로다() {
        aiComposesOnly(c -> true);
        ItineraryDraft base = run(new ItineraryRequest("제주", "2027-01-16", "2027-01-18", 4, null, null, null, null, null, null));
        aiEdits(List.of());

        ItineraryDraft d = run(new ItineraryRequest("제주", null, null, null, null, null, base.draftId(), "거기에 애월 카페 하나 넣어줘",
                null, null, null, List.of("애월 카페"), null, null));

        assertThat(d.people()).isEqualTo(4);
        assertThat(d.days()).flatExtracting(ItineraryDraft.Day::items).extracting(ItineraryDraft.Item::attractionNo)
                .containsAll(base.days().stream().flatMap(x -> nos(x).stream()).toList())
                .hasSize(base.days().stream().mapToInt(x -> x.items().size()).sum() + 1);
        long same = java.util.stream.IntStream.range(0, 3)
                .filter(i -> d.days().get(i).items().equals(base.days().get(i).items())).count();
        assertThat(same).isEqualTo(2);
        // 넣은 날도 있던 곳이 두 시간 넘게 밀리지 않는다
        for (int i = 0; i < 3; i++) {
            for (ItineraryDraft.Item was : base.days().get(i).items()) {
                ItineraryDraft.Item now = d.days().get(i).items().stream()
                        .filter(it -> it.attractionNo() == was.attractionNo()).findFirst().orElseThrow();
                assertThat(ItineraryRoutePlanner.minutes(now.time(), 0) - ItineraryRoutePlanner.minutes(was.time(), 0))
                        .isBetween(0, 120);
            }
        }
    }

    @Test
    void 이름으로_부탁한_장소가_자료에_없으면_이유를_알린다() {
        busanAlone();
        aiEdits(List.of());

        PipelineResult r = pipeline.run(new ItineraryRequest("부산", null, null, null, null, null, "base", "없는장소이름123 넣어줘",
                List.of("없는장소이름123"), null), "c1", store, x -> {
                });

        assertThat(((PipelineResult.Rejected) r).message()).contains("'없는장소이름123'은(는) 여행지 자료에서 찾지 못했어요");
    }

    // ---------- 5. 여러 구군 ----------

    @Test
    void 해운대랑_기장_하루_코스에는_두_곳이_모두_들어간다() {
        aiComposesOnly(c -> Integer.valueOf(16).equals(c.gugunCode())); // AI 가 해운대만 고른다

        ItineraryDraft d = run(new ItineraryRequest("부산 해운대구, 기장군", null, null, null, null, null, null, null, null, 0));

        assertThat(d.region().gugunCodes()).containsExactly(16, 3);
        assertThat(d.region().gugunCode()).isNull();
        assertThat(d.region().name()).isEqualTo("부산 해운대구·기장군");
        assertThat(d.days()).hasSize(1);
        assertThat(d.days().getFirst().items()).extracting(it -> attractions.selectByNo(it.attractionNo()).getSiGunGuCode())
                .contains(16, 3).isSubsetOf(16, 3);
        // 기장이 빠졌다고 한 번 다시 짜게 한 뒤에도 없으면 코드가 넣는다
        verify(ai, times(2)).compose(any(), any(), any(), any(), any());
        verify(popular).record(6, 16, PopularRegionService.AI, null);
        verify(popular).record(6, 3, PopularRegionService.AI, null);
    }

    @Test
    void 여러_구군이면_후보도_구군마다_고르게_뽑는다() {
        aiComposesOnly(c -> true);
        run(new ItineraryRequest("강원 강릉시, 속초시", null, null, null, null, null, null, null, null, 1));

        var pool = org.mockito.ArgumentCaptor.forClass(CandidatePool.class);
        verify(ai, org.mockito.Mockito.atLeastOnce()).compose(any(), pool.capture(), any(), any(), any());
        var byGugun = pool.getValue().attractions().stream()
                .collect(java.util.stream.Collectors.groupingBy(Candidate::gugunCode, java.util.stream.Collectors.counting()));
        assertThat(byGugun).hasSize(2);
        assertThat(byGugun.values()).allMatch(n -> n >= 10);
    }

    // ---------- 6. 먹방 ----------

    @Test
    void 먹방이면_하루에_식사와_간식을_세_곳_이상_넣는다() {
        // AI 가 관광지 위주로 짜고 식사는 하루 한 곳도 안 넣는다
        aiComposesOnly(c -> c.contentTypeId() != FOOD);

        ItineraryDraft d = run(new ItineraryRequest("전북 전주시", null, null, null, null, "먹방", null, null, null, 1));

        assertThat(d.days()).hasSize(2).allSatisfy(day -> assertThat(day.items().stream()
                .filter(it -> "음식점".equals(it.contentType())).count())
                .isGreaterThanOrEqualTo(3));
        var pool = org.mockito.ArgumentCaptor.forClass(CandidatePool.class);
        verify(ai, org.mockito.Mockito.atLeastOnce()).compose(any(), pool.capture(), any(), any(), any());
        long food = pool.getValue().attractions().stream().filter(c -> c.contentTypeId() == FOOD).count();
        long sights = pool.getValue().attractions().stream()
                .filter(c -> c.contentTypeId() != FOOD && c.contentTypeId() != 32).count();
        assertThat(food).isGreaterThan(sights);
    }

    // ---------- 7. 친구들 ----------

    @Test
    void 친구들이라고만_하면_세_명으로_가정하고_가정을_남긴다() {
        aiComposesOnly(c -> true);

        // AI 가 습관처럼 2명을 넣어도 "친구들"이면 3명이다
        ItineraryDraft d = run(new ItineraryRequest("부산", null, null, 2, "친구들", null, null, null, null, 1));

        assertThat(d.people()).isEqualTo(3);
        assertThat(d.companions()).isEqualTo("친구들");
        assertThat(d.assumptions()).contains("3명으로 가정했어요");
    }

    // ---------- 실패와 다시 짜기 ----------

    @Test
    void 수정에_실패하면_저장하지_않고_못_고쳤다고_알린다() {
        ItineraryDraft base = busanAlone();
        when(ai.edit(any(), any(), any(), any())).thenThrow(new AiStepException("실패"));

        PipelineResult r = pipeline.run(edit("부산", null, "둘째날 널널하게", null, null), "c1", store, x -> {
        });

        assertThat(r).isEqualTo(new PipelineResult.Rejected(ItineraryPipeline.EDIT_FAILED));
        assertThat(store.latest("c1")).contains(base);
        verify(ai, never()).compose(any(), any(), any(), any(), any());
    }

    @Test
    void 인원만_바꾸면_AI를_부르지_않고_장소를_그대로_둔다() {
        ItineraryDraft base = busanAlone();

        ItineraryDraft d = run(new ItineraryRequest(null, null, null, 4, "친구들", null, "base", null, null, null));

        assertThat(d.people()).isEqualTo(4);
        assertThat(d.days()).isEqualTo(base.days());
        verify(ai, never()).edit(any(), any(), any(), any());
    }

    @Test
    void 하루_늘리면_기존_날은_그대로이고_새_날만_채운다() {
        ItineraryDraft base = busanAlone();
        aiEdits(List.of());

        ItineraryDraft d = run(new ItineraryRequest("부산", null, null, null, null, null, "base", "하루 더 늘려줘", null, 2));

        assertThat(d.days()).hasSize(3);
        assertThat(d.people()).isEqualTo(1);
        for (int i = 0; i < 2; i++) {
            assertThat(d.days().get(i).items()).containsAll(base.days().get(i).items());
        }
        assertThat(visits(d.days().get(2))).isGreaterThanOrEqualTo(3);
        assertThat(d.days()).flatExtracting(ItineraryDraft.Day::items).extracting(ItineraryDraft.Item::attractionNo)
                .doesNotHaveDuplicates();
    }

    @Test
    void 처음부터_다시_짜면_조건은_이어받고_장소는_새로_고른다() {
        busanAlone();
        aiComposesOnly(c -> true);

        ItineraryDraft d = run(new ItineraryRequest("부산", null, null, null, null, null, "base", "처음부터 다시 짜줘", null, null,
                null, null, null, true));

        assertThat(d.people()).isEqualTo(1);
        assertThat(d.style()).isEqualTo("바다");
        assertThat(d.days()).hasSize(2);
        verify(ai, never()).edit(any(), any(), any(), any());
    }

    @Test
    void 지역이_바뀌면_인원과_기간만_이어받고_새로_짠다() {
        busanAlone();
        aiComposesOnly(c -> true);

        ItineraryDraft d = run(edit("경북 경주시", null, "부산 말고 경주로 바꿔줘", null, null));

        assertThat(d.region().name()).isEqualTo("경상북도 경주시");
        assertThat(d.people()).isEqualTo(1);
        assertThat(d.days()).hasSize(2);
    }

    @Test
    void 한_날만_다른_시도로_바꿔_달라면_그날만_새로_짜고_이동편을_넣는다() {
        ItineraryDraft base = busanAlone();
        aiComposesOnly(c -> true);

        ItineraryDraft d = run(edit("경북 경주시", null, "둘째 날은 경주로 바꿔줘", null, null));

        assertThat(d.dayRegions()).extracting(ItineraryDraft.Region::sidoCode).containsExactly(6, 35);
        assertThat(nos(d.days().get(0))).containsAll(nos(base.days().get(0)));
        assertThat(d.days().get(1).items()).isNotEmpty().allSatisfy(it -> {
            assertThat(it.lat()).isBetween(35.6, 36.1);
            assertThat(it.lng()).isBetween(128.9, 129.6);
        });
        assertThat(d.moves()).singleElement().satisfies(m -> {
            assertThat(m.dayNo()).isEqualTo(2);
            assertThat(m.estimated()).isTrue();
            assertThat(ItineraryRoutePlanner.minutes(d.days().get(1).items().getFirst().time(), 0))
                    .isGreaterThanOrEqualTo(m.openFrom());
        });
        assertThat(store.find("base")).contains(base); // 기존 초안은 남아 있다
    }

    @Test
    void 다른_대화의_최근_초안은_기준으로_쓰지_않는다() {
        busanAlone();
        aiComposesOnly(c -> true);

        PipelineResult r = pipeline.run(edit("부산", null, "둘째날 널널하게", null, null), "other", store, x -> {
        });

        assertThat(((PipelineResult.Done) r).draft().conversationId()).isEqualTo("other");
        assertThat(((PipelineResult.Done) r).changes()).isNull();
        verify(ai, never()).edit(any(), any(), any(), any());
    }

    // ---------- 실제 AI 가 말하지 않은 값을 넘긴 경우 ----------

    @Test
    void 기간_이야기가_없으면_AI가_당일로_넘겨도_다른_날이_사라지지_않는다() {
        List<Attraction> s = of(35, 2, 12, 4);
        List<Attraction> f = of(35, 2, FOOD, 2);
        ItineraryDraft base = save(new ItineraryDraft.Region(35, 2, "경상북도 경주시"), TODAY.plusDays(20), 1, "혼자", "보통",
                List.of(List.of(item(1, s.get(0), "10:00", 90), item(2, f.get(0), "18:00", 60)),
                        List.of(item(1, s.get(1), "10:00", 90)), List.of(item(1, s.get(2), "10:00", 90))));
        aiEdits(List.of(), new EditOp("ADD", 1, null, f.get(1).getNo(), null, "18:00", 60, false, "저녁이에요"));
        ItineraryRequest r = new ItineraryRequest("부산 해운대구", "12/25", null, 2, "친구들", "맛집", null, "첫날 저녁 식당 추가", null, 0,
                "CAR", List.of("경주 저녁 먹을 데"), null, true);

        PipelineResult result = pipeline.run(r, "c1", store, text -> {
        }, "첫날 저녁에 먹을 데도 넣어줘");

        // 저녁이 이미 있으니 하나 더 넣지 않고, 있다고 알린다
        assertThat(result).isInstanceOfSatisfying(PipelineResult.Rejected.class,
                no -> assertThat(no.message()).contains("식당이 이미 있어요", f.get(0).getTitle()));
        assertThat(store.latest("c1")).contains(base);
    }

    @Test
    void 사용자가_말한_값만_남긴다() {
        ItineraryDraft base = save(new ItineraryDraft.Region(35, 2, "경상북도 경주시"), null, 1, "혼자", "보통",
                List.of(List.of(item(1, of(35, 2, 12, 1).get(0), "10:00", 90))));
        ItineraryRequest all = new ItineraryRequest("부산 해운대구", "12/25", "12/26", 4, "친구들", "맛집", "b", "메모", null, 1, "CAR",
                null, null, true);

        assertThat(Spoken.only(all, base, "둘째날 너무 빡센데 좀 널널하게")).satisfies(r -> {
            assertThat(java.util.Arrays.asList(r.region(), r.startDate(), r.endDate(), r.people(), r.companions(), r.style(), r.nights(),
                    r.transport(), r.rebuild())).containsOnlyNulls();
            assertThat(r.refineNote()).isEqualTo("메모");
        });
        assertThat(Spoken.only(all, base, "하루에 너무 많아 2일차만 줄여줘").nights()).isNull();
        assertThat(Spoken.only(all, base, "하루 더 늘려줘").nights()).isEqualTo(1);
        assertThat(Spoken.only(all, base, "마지막 날은 빼줘").nights()).isEqualTo(1);
        assertThat(Spoken.only(all, base, "크리스마스 25일에 갈래").startDate()).isEqualTo("12/25");
        assertThat(Spoken.only(all, base, "친구 셋도 같이 가기로 했어")).satisfies(r -> assertThat(r.people()).isEqualTo(4));
        assertThat(Spoken.only(all, base, "렌트카로 바꿔줘").transport()).isEqualTo("CAR");
        assertThat(Spoken.only(all, base, "해운대로 바꿔줘").region()).isEqualTo("부산 해운대구");
        assertThat(Spoken.only(all, base, "맛집 위주로 바꿔줘").style()).isEqualTo("맛집");
        assertThat(Spoken.only(all, base, "처음부터 다시 짜줘").rebuild()).isTrue();
        assertThat(Spoken.only(all, base, "응 그렇게 해줘").nights()).isNull();
        assertThat(Spoken.only(all, base, null)).isSameAs(all);
    }

    @Test
    void 저녁이_이미_있어도_하나_더_넣어_달라면_넣는다() {
        List<Attraction> s = of(35, 2, 12, 1);
        List<Attraction> f = of(35, 2, FOOD, 2);
        save(new ItineraryDraft.Region(35, 2, "경상북도 경주시"), null, 2, null, "보통",
                List.of(List.of(item(1, s.get(0), "10:00", 90), item(2, f.get(0), "18:00", 60))));
        aiEdits(List.of(), new EditOp("ADD", 1, null, f.get(1).getNo(), null, "19:20", 60, false, "하나 더예요"));

        PipelineResult result = pipeline.run(edit(null, null, "첫날 저녁 먹을 데 하나 더 넣어줘", null, null), "c1", store, text -> {
        }, "첫날 저녁 먹을 데 하나 더 넣어줘");

        assertThat(result).isInstanceOfSatisfying(PipelineResult.Done.class, d -> assertThat(d.draft().days().get(0).items())
                .filteredOn(it -> "음식점".equals(it.contentType())).hasSize(2));
    }

    @Test
    void 옆_도시의_장소를_이름으로_더하면_지역을_말하지_않아도_넓히고_기존_장소는_둔다() {
        Attraction sokcho = of(32, 5, 12, 1).get(0);
        Attraction beach = place(32, 1, "경포대");
        ItineraryDraft base = save(new ItineraryDraft.Region(32, 5, "강원특별자치도 속초시"), null, 2, null, "보통",
                List.of(List.of(item(1, sokcho, "10:00", 90))));
        aiEdits(List.of());
        ItineraryRequest r = new ItineraryRequest("강원 강릉시", null, null, null, null, null, base.draftId(), "경포대 추가",
                List.of(beach.getTitle()), null);

        PipelineResult result = pipeline.run(r, "c1", store, text -> {
        }, "경포대도 넣어줘");

        assertThat(result).isInstanceOfSatisfying(PipelineResult.Done.class,
                d -> assertThat(nos(d.draft().days().get(0))).contains(sokcho.getNo(), beach.getNo()));
    }

    // ---------- 실제 AI 재시험에서 나온 문제 ----------

    private PipelineResult say(String message, List<String> wants) {
        return pipeline.run(edit(null, null, message, wants, null), "c1", store, text -> {
        }, message);
    }

    @Test
    void 첫날_마지막에_카페를_넣으면_숙소_앞_마지막_순서에_들어간다() {
        List<Attraction> s = of(38, 13, 12, 3);
        Attraction inn = of(38, 13, 32, 1).get(0);
        save(new ItineraryDraft.Region(38, 13, "전라남도 여수시"), null, 1, "혼자", "보통",
                List.of(List.of(item(1, s.get(0), "10:00", 90), item(2, s.get(1), "16:00", 90), item(3, inn, "20:30", 60)),
                        List.of(item(1, s.get(2), "10:00", 90))));
        aiEdits(List.of());

        PipelineResult result = say("첫날 마지막에 카페 하나만 넣어줘", List.of("카페"));

        assertThat(result).isInstanceOfSatisfying(PipelineResult.Done.class, d -> {
            List<ItineraryDraft.Item> day = d.draft().days().get(0).items();
            assertThat(day).hasSize(4);
            assertThat(day.get(2).contentType()).isEqualTo("음식점");
            assertThat(day.get(2).time()).isGreaterThan("17:00");
            assertThat(day.get(3).attractionNo()).isEqualTo(inn.getNo());
        });
    }

    @Test
    void 빼_달라고_한_곳은_하루를_늘려도_다시_나오지_않는다() {
        List<Attraction> s = of(38, 13, 12, 3);
        ItineraryDraft base = save(new ItineraryDraft.Region(38, 13, "전라남도 여수시"), null, 1, "혼자", "보통",
                List.of(List.of(item(1, s.get(0), "10:00", 90)), List.of(item(1, s.get(1), "10:00", 90), item(2, s.get(2), "14:00", 90))));
        aiEdits(List.of(), new EditOp("REMOVE", 2, s.get(1).getNo(), null, null, null, null, null, null));
        PipelineResult first = say("둘째날 첫 번째 장소는 빼줘", null);
        assertThat(first).isInstanceOfSatisfying(PipelineResult.Done.class,
                d -> assertThat(d.draft().removed()).containsExactly(s.get(1).getNo()));

        aiEdits(List.of(), new EditOp("ADD", 3, null, s.get(1).getNo(), null, "10:00", 90, false, "다시 넣어요"));
        PipelineResult longer = pipeline.run(new ItineraryRequest(null, null, null, null, null, null, null, "하루 더 늘려서 2박3일로",
                null, 2), "c1", store, text -> {
                }, "하루 더 늘려서 2박3일로 해줘");

        assertThat(longer).isInstanceOfSatisfying(PipelineResult.Done.class, d -> {
            assertThat(d.draft().days()).hasSize(3);
            assertThat(d.draft().days().get(2).items()).isNotEmpty();
            assertThat(d.draft().days()).allSatisfy(day -> assertThat(nos(day)).doesNotContain(s.get(1).getNo()));
            assertThat(d.draft().removed()).containsExactly(s.get(1).getNo());
        });
        assertThat(base.removed()).isNull();
    }

    @Test
    void 점심을_막창집으로_바꾸면_점심만_막창집이_되고_부탁하지_않은_곳은_들어가지_않는다() {
        Attraction church = place(4, null, "계산동성당");
        List<Attraction> s = of(4, church.getSiGunGuCode(), 12, 3).stream().filter(a -> a.getNo() != church.getNo()).toList();
        List<Attraction> f = of(4, church.getSiGunGuCode(), FOOD, 2);
        save(new ItineraryDraft.Region(4, null, "대구"), null, 4, "친구", "보통",
                List.of(List.of(item(1, s.get(0), "10:00", 90), item(2, f.get(0), "12:30", 60), item(3, s.get(1), "14:00", 90),
                        item(4, f.get(1), "18:00", 60))));
        aiEdits(List.of(), new EditOp("ADD", 1, null, church.getNo(), null, "19:30", 60, false, "대신 넣어요"));

        PipelineResult result = say("점심은 막창집으로 바꿔줘", List.of("대구 막창집"));

        assertThat(result).isInstanceOfSatisfying(PipelineResult.Done.class, d -> {
            List<ItineraryDraft.Item> day = d.draft().days().get(0).items();
            assertThat(day).hasSize(4);
            assertThat(day.get(1).name()).contains("막창");
            assertThat(nos(d.draft().days().get(0))).contains(s.get(0).getNo(), s.get(1).getNo(), f.get(1).getNo())
                    .doesNotContain(church.getNo(), f.get(0).getNo());
        });
    }

    @Test
    void 당일치기라고_했으면_AI가_이틀로_넘겨도_하루만_짠다() {
        aiComposesOnly(c -> true);
        PipelineResult result = pipeline.run(new ItineraryRequest("강원 강릉시", "2026-12-12", "2026-12-13", null, null, null, null, null,
                null, null), "c1", store, text -> {
                }, "이번 주말에 강릉 당일치기 코스 짜줘");

        assertThat(result).isInstanceOfSatisfying(PipelineResult.Done.class, d -> {
            assertThat(d.draft().days()).hasSize(1);
            assertThat(d.draft().startDate()).isEqualTo(LocalDate.of(2026, 12, 12));
            assertThat(d.draft().endDate()).isEqualTo(LocalDate.of(2026, 12, 12));
        });
        assertThat(Spoken.nights("경주 2박3일 짜줘")).isEqualTo(2);
        assertThat(Spoken.nights("1박2일 말고 2박3일로")).isNull();
        assertThat(Spoken.nights("당일치기 말고 하루 더")).isNull();
        assertThat(Spoken.nights("해운대랑 기장 하루 코스 ㄱㄴ?")).isZero();
        assertThat(Spoken.nights("하루 더 늘려줘")).isNull();
        assertThat(Spoken.nights("부산 박물관 5곳")).isNull();
    }

    @Test
    void 해산물만_빼_달라면_해당하지_않는_식당은_AI가_바꾸려_해도_그대로다() {
        List<Attraction> s = of(35, 2, 12, 1);
        List<Attraction> f = of(35, 2, FOOD, 2);
        Attraction sundae = place(37, null, "조점례남문피순대");
        save(new ItineraryDraft.Region(37, null, "전북특별자치도"), null, 3, "친구들", "먹방",
                List.of(List.of(item(1, s.get(0), "10:00", 90), item(2, sundae, "12:00", 60))));
        aiEdits(List.of(), new EditOp("REPLACE", 1, sundae.getNo(), f.get(1).getNo(), null, null, null, null, "바꿨어요"));

        PipelineResult result = pipeline.run(edit(null, null, "한 명이 해산물 못 먹어 바꿔줘", null, List.of("해산물")), "c1", store, text -> {
        }, "한 명이 해산물 못 먹어 바꿔줘");

        assertThat(result).isInstanceOfSatisfying(PipelineResult.Done.class, d -> {
            assertThat(nos(d.draft().days().get(0))).contains(sundae.getNo());
            assertThat(d.changes()).contains("원래 없었어요");
        });
    }

    @Test
    void 숙소는_하루의_마지막에만_두고_다음_날이_있으면_저녁과_숙소를_채운다() {
        List<Attraction> s = of(35, 2, 12, 3);
        List<Attraction> inns = of(35, 2, 32, 2);
        List<ItineraryDraft.Day> days = List.of(
                new ItineraryDraft.Day(1, null, null, List.of(item(1, inns.get(0), "08:00", 60), item(2, s.get(0), "10:00", 90),
                        item(3, s.get(1), "14:00", 90))),
                new ItineraryDraft.Day(2, null, null, List.of(item(1, s.get(2), "10:00", 90))));
        assertThat(DraftEditor.untidy(days)).isTrue();
        CandidatePool pool = new CandidatePool(inns.stream().map(CandidateCollector::toCandidate).toList(), List.of(), List.of(),
                java.util.Map.of(), List.of(), List.of());
        NormalizedRequest req = ((NormalizeResult.Ok) new RequestNormalizer(regions,
                Clock.fixed(TODAY.atTime(9, 0).atZone(SEOUL).toInstant(), SEOUL))
                .normalize(new ItineraryRequest("경북 경주시", null, null, 2, null, null, null, null, null, 1))).request();
        DraftEditor editor = new DraftEditor(days, pool, EditNote.of(null, 2), req, List.of());

        editor.tidy(here -> of(35, 2, FOOD, 30).stream().map(CandidateCollector::toCandidate).toList());

        List<ItineraryDraft.Item> first = editor.result(null).get(0).items();
        assertThat(first.getLast().contentType()).isEqualTo("숙박");
        assertThat(first.subList(0, first.size() - 1)).noneMatch(it -> "숙박".equals(it.contentType()));
        assertThat(first).filteredOn(it -> "음식점".equals(it.contentType())).singleElement()
                .satisfies(it -> assertThat(it.time()).isBetween("17:00", "19:30"));
        assertThat(DraftEditor.untidy(editor.result(null))).isFalse();
    }
}
