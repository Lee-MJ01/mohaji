package com.ssafy.bu0305.ai.itinerary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import com.ssafy.bu0305.ai.chat.DraftStore;
import com.ssafy.bu0305.ai.itinerary.CandidatePool.Candidate;
import com.ssafy.bu0305.ai.itinerary.ItineraryPipeline.PipelineResult;
import com.ssafy.bu0305.ai.itinerary.RegionScope.Kind;
import com.ssafy.bu0305.model.dto.Sido;
import com.ssafy.bu0305.model.mapper.AttractionMapper;
import com.ssafy.bu0305.model.mapper.RegionMapper;
import com.ssafy.bu0305.model.service.PopularRegionService;

class ItineraryPipelineTest {

    private static final LocalDate D = LocalDate.of(2026, 12, 1);
    private static final RegionScope METRO = new RegionScope(6, null, "부산", Kind.METRO_CITY);
    private static final ItineraryRequest REQ = new ItineraryRequest("부산", "12/1", "12/2", 2, null, null, null,
            null, null, null);

    RequestNormalizer normalizer = mock(RequestNormalizer.class);
    CandidateCollector collector = mock(CandidateCollector.class);
    IssueJudge judge = mock(IssueJudge.class);
    ItineraryComposer composer = mock(ItineraryComposer.class);
    SimpleComposer simple = mock(SimpleComposer.class);
    DraftStore store = mock(DraftStore.class);
    PopularRegionService popularRegionService = mock(PopularRegionService.class);
    StepListener steps = mock(StepListener.class);
    ItineraryPipeline pipeline;
    NormalizedRequest nreq;

    @BeforeEach
    void setUp() {
        pipeline = new ItineraryPipeline(normalizer, collector, judge, composer, simple,
                new ItineraryRoutePlanner(mock(AttractionMapper.class)), new DraftValidator(),
                Clock.system(ZoneId.of("Asia/Seoul")), popularRegionService);
        nreq = new NormalizedRequest(METRO, D, D.plusDays(1), 2, null, null, List.of("가정"), null, null, List.of(), false);
        when(normalizer.normalize(REQ)).thenReturn(new NormalizeResult.Ok(nreq));
        when(judge.judge(any(), any())).thenReturn(List.of());
    }

    private static ItineraryDraft.Item item(int no, String name) {
        return new ItineraryDraft.Item(1, no, name, "관광지", "10:00", 60, "r", null);
    }

    private static CandidatePool pool(List<Candidate> c) {
        return new CandidatePool(c, List.of(), List.of(), Map.of(D, new ItineraryDraft.Weather("맑음", "sun")),
                List.of(), List.of("뉴스를 못 가져왔어요"));
    }

    private static List<Candidate> near(int n) {
        List<Candidate> l = new ArrayList<>();
        for (int i = 1; i <= n; i++) {
            l.add(new Candidate(i, "P" + i, 12, 35.0 + i * 0.001, 129.0, 1, "a", 1));
        }
        return l;
    }

    private static ItineraryComposer.Composed composed(List<ItineraryDraft.Day> days, String... missing) {
        return new ItineraryComposer.Composed(days, List.of(missing));
    }

    private static List<ItineraryDraft.Day> goodDays() {
        return List.of(
                new ItineraryDraft.Day(1, D, null, List.of(item(1, "P1"), item(2, "P2"), item(3, "P3"))),
                new ItineraryDraft.Day(2, D.plusDays(1), null,
                        List.of(item(4, "P4"), item(5, "P5"), item(6, "P6"))));
    }

    private static List<ItineraryDraft.Day> farDays() {
        return List.of(
                new ItineraryDraft.Day(1, D, null, List.of(item(1, "P1"), item(2, "P2"), item(3, "P3"))),
                new ItineraryDraft.Day(2, D.plusDays(1), null,
                        List.of(item(4, "P4"), item(9, "Far"), item(5, "P5"))));
    }

    private List<Candidate> nearPlusFar() {
        List<Candidate> c = new ArrayList<>(near(6));
        c.add(new Candidate(9, "Far", 12, 35.8, 129.0, 1, "a", 1));
        return c;
    }

    private void runWithBase(String baseConversationId) {
        ItineraryRequest withBase = new ItineraryRequest("부산", "12/1", "12/2", 2, null, null, "base1", null, null, null);
        NormalizedRequest n = new NormalizedRequest(METRO, D, D.plusDays(1), 2, null, null, List.of("가정"), "base1",
                null, List.of(), false);
        when(normalizer.normalize(withBase)).thenReturn(new NormalizeResult.Ok(n));
        when(store.find("base1")).thenReturn(java.util.Optional.of(new ItineraryDraft("base1", baseConversationId)));
        when(collector.collect(any(), any(), any())).thenReturn(pool(near(8)));
        when(composer.compose(any(), any(), any(), any(), any())).thenReturn(composed(goodDays()));
        pipeline.run(withBase, "c1", store, steps);
    }

    @Test
    void zigzagDay_isReorderedBeforeValidation_noOverLimitRetry() {
        List<Candidate> c = new ArrayList<>(near(6));
        c.add(new Candidate(9, "Far1", 12, 35.5, 129.0, 1, "a", 1));
        c.add(new Candidate(10, "Far2", 12, 35.501, 129.0, 1, "a", 1));
        when(collector.collect(any(), any(), any())).thenReturn(pool(c));
        List<ItineraryDraft.Day> zig = List.of(
                new ItineraryDraft.Day(1, D, null,
                        List.of(item(1, "P1"), item(9, "Far1"), item(2, "P2"), item(10, "Far2"))),
                new ItineraryDraft.Day(2, D.plusDays(1), null,
                        List.of(item(4, "P4"), item(5, "P5"), item(6, "P6"))));
        when(composer.compose(any(), any(), any(), any(), any())).thenReturn(composed(zig));

        PipelineResult r = pipeline.run(REQ, "c1", store, steps);

        verify(composer, times(1)).compose(any(), any(), any(), any(), any());
        ItineraryDraft draft = ((PipelineResult.Done) r).draft();
        assertThat(draft.days().get(0).items()).extracting(ItineraryDraft.Item::attractionNo)
                .isIn(List.of(1, 2, 9, 10), List.of(10, 9, 2, 1));
        assertThat(draft.warnings()).noneMatch(w -> w.contains("이동이 길어요"));
    }

    @Test
    void baseDraft_fromAnotherConversation_isIgnored() {
        runWithBase("other-conversation");
        verify(composer).compose(any(), any(), any(), isNull(), any());
    }

    @Test
    void baseDraft_fromSameConversation_isUsed() {
        runWithBase("c1");
        verify(composer).compose(any(), any(), any(), argThat((ItineraryDraft b) -> b != null && "base1".equals(b.draftId())),
                any());
    }

    private static ItineraryDraft baseWithItems(String conversationId) {
        return new ItineraryDraft("base1", conversationId, "t", null, D, D.plusDays(1), 2, List.of(), "AI",
                List.of(new ItineraryDraft.Day(1, D, null, List.of(item(3, "P3"), item(1, "P1"))),
                        new ItineraryDraft.Day(2, D.plusDays(1), null, List.of(item(2, "P2"), item(3, "P3")))),
                List.of(), List.of(), null, false);
    }

    private void runRefining(ItineraryDraft base) {
        ItineraryRequest withBase = new ItineraryRequest("부산", "12/1", "12/2", 2, null, null, "base1", null, null, null);
        NormalizedRequest n = new NormalizedRequest(METRO, D, D.plusDays(1), 2, null, null, List.of("가정"), "base1",
                null, List.of(), false);
        when(normalizer.normalize(withBase)).thenReturn(new NormalizeResult.Ok(n));
        when(store.find("base1")).thenReturn(java.util.Optional.of(base));
        when(collector.collect(any(), any(), any())).thenReturn(pool(near(8)));
        when(composer.compose(any(), any(), any(), any(), any())).thenReturn(composed(goodDays()));
        pipeline.run(withBase, "c1", store, steps);
    }

    @Test
    void baseDraft_isLookedUpBeforeCollect_andItsPlacesPassedToCollector() {
        runRefining(baseWithItems("c1"));

        InOrder order = inOrder(store, collector);
        order.verify(store).find("base1");
        order.verify(collector).collect(any(), eq(List.of(3, 1, 2)), any());
    }

    @Test
    void baseDraft_fromAnotherConversation_passesNoBaseNos() {
        runRefining(baseWithItems("other-conversation"));

        verify(collector).collect(any(), eq(List.of()), any());
    }

    @Test
    void noBaseDraft_passesNoBaseNos() {
        when(collector.collect(any(), any(), any())).thenReturn(pool(near(8)));
        when(composer.compose(any(), any(), any(), any(), any())).thenReturn(composed(goodDays()));

        pipeline.run(REQ, "c1", store, steps);

        verify(collector).collect(any(), eq(List.of()), any());
    }

    @Test
    void pipeline_undated_omitsProcessingDatesAndKeepsAllRequestedDays() {
        ItineraryRequest request = new ItineraryRequest("부산", null, null, 2, null, null, null, null, null, 2);
        NormalizedRequest undated = new NormalizedRequest(METRO, D, D.plusDays(2), 2, null, null, List.of(),
                null, null, List.of(), true);
        when(normalizer.normalize(request)).thenReturn(new NormalizeResult.Ok(undated));
        CandidatePool candidates = pool(near(8));
        when(collector.collect(eq(undated), any(), any())).thenReturn(candidates);
        when(composer.compose(any(), any(), any(), any(), any())).thenReturn(composed(goodDays()));

        ItineraryDraft draft = ((PipelineResult.Done) pipeline.run(request, "c1", store, steps)).draft();

        assertThat(draft.undated()).isTrue();
        assertThat(draft.startDate()).isNull();
        assertThat(draft.endDate()).isNull();
        assertThat(draft.days()).hasSize(3).allSatisfy(day -> {
            assertThat(day.date()).isNull();
            assertThat(day.weather()).isNull();
        });
        verify(judge).judge(undated, candidates);
        verify(store).save(draft);
    }

    @Test
    void refiningUndatedDraft_preservesDurationAndUsesOnlyTheNewDatesIfSupplied() {
        ZoneId seoul = ZoneId.of("Asia/Seoul");
        Clock clock = Clock.fixed(D.atStartOfDay(seoul).toInstant(), seoul);
        RegionMapper regions = mock(RegionMapper.class);
        Sido busan = new Sido();
        busan.setSidoCode(6);
        busan.setSidoName("부산");
        when(regions.selectSidos()).thenReturn(List.of(busan));
        pipeline = new ItineraryPipeline(new RequestNormalizer(regions, clock), collector, judge, composer, simple,
                new ItineraryRoutePlanner(mock(AttractionMapper.class)), new DraftValidator(), clock, popularRegionService);
        ItineraryDraft original = new ItineraryDraft("base", "c1", "부산 2박 3일",
                new ItineraryDraft.Region(6, null, "부산"), null, null, 2, List.of(), "AI",
                List.of(new ItineraryDraft.Day(1, null, null, List.of()), new ItineraryDraft.Day(2, null, null, List.of()),
                        new ItineraryDraft.Day(3, null, null, List.of())), List.of(), List.of(), null, true);
        when(store.find("base")).thenReturn(java.util.Optional.of(original));
        when(collector.collect(any(), any(), any())).thenReturn(pool(near(8)));
        when(composer.compose(any(), any(), any(), any(), any())).thenReturn(composed(goodDays()));

        ItineraryRequest noDate = new ItineraryRequest(null, null, null, 2, null, null, "base", "수정", null, null);
        ItineraryDraft revised = ((PipelineResult.Done) pipeline.run(noDate, "c1", store, steps)).draft();
        assertThat(revised.undated()).isTrue();
        assertThat(revised.days()).hasSize(3);

        ItineraryRequest date = new ItineraryRequest(null, "2026-12-01", null, 2, null, null, "base", "수정", null, null);
        ItineraryDraft dated = ((PipelineResult.Done) pipeline.run(date, "c1", store, steps)).draft();
        assertThat(dated.undated()).isFalse();
        assertThat(dated.startDate()).isEqualTo(D);
        assertThat(dated.endDate()).isEqualTo(D.plusDays(2));
        assertThat(dated.days().getFirst().weather()).isNotNull();
    }

    @Test
    void pipeline_rejected_passthrough() {
        when(normalizer.normalize(REQ)).thenReturn(new NormalizeResult.Rejected("안돼요"));
        PipelineResult r = pipeline.run(REQ, "c1", store, steps);
        assertThat(((PipelineResult.Rejected) r).message()).isEqualTo("안돼요");
        verify(store, never()).save(any());
    }

    @Test
    void pipeline_savesDraft_andEmitsStepsInOrder() {
        when(collector.collect(any(), any(), any())).thenReturn(pool(near(8)));
        when(composer.compose(any(), any(), any(), any(), any())).thenReturn(composed(goodDays()));

        PipelineResult r = pipeline.run(REQ, "c1", store, steps);

        ItineraryDraft d = ((PipelineResult.Done) r).draft();
        ArgumentCaptor<ItineraryDraft> cap = ArgumentCaptor.forClass(ItineraryDraft.class);
        InOrder saved = inOrder(store, popularRegionService);
        saved.verify(store).save(cap.capture());
        saved.verify(popularRegionService).record(6, null, PopularRegionService.AI, null);
        assertThat(cap.getValue()).isEqualTo(d);
        assertThat(d.mode()).isEqualTo("AI");
        assertThat(d.title()).isEqualTo("부산 1박 2일");
        assertThat(d.conversationId()).isEqualTo("c1");
        assertThat(d.draftId()).isNotBlank();
        assertThat(d.days().get(0).weather().summary()).isEqualTo("맑음");
        assertThat(d.days().get(1).weather()).isNull();
        assertThat(d.warnings()).containsExactly("뉴스를 못 가져왔어요");
        InOrder o = inOrder(steps);
        o.verify(steps).step("부산 1박 2일로 정리했어요");
        o.verify(steps).step("통제·행사 소식을 확인했어요");
        o.verify(steps).step("동선을 짜고 있어요");
        o.verify(steps).step("일정을 점검했어요");
    }

    @Test
    void pipeline_overLimit_retriesOnceThenWarns() {
        when(collector.collect(any(), any(), any())).thenReturn(pool(nearPlusFar()));
        when(composer.compose(any(), any(), any(), any(), any())).thenReturn(composed(farDays()));

        ItineraryDraft d = ((PipelineResult.Done) pipeline.run(REQ, "c1", store, steps)).draft();

        verify(composer, times(2)).compose(any(), any(), any(), any(), any());
        verify(composer).compose(any(), any(), any(), any(),
                argThat((String s) -> s != null && s.startsWith("2일차 이동이 ") && s.endsWith("km로 길어요")));
        assertThat(d.warnings()).contains("2일차 이동이 길어요");
        assertThat(d.mode()).isEqualTo("AI");
    }

    @Test
    void pipeline_overLimit_retryFixes_noWarning() {
        when(collector.collect(any(), any(), any())).thenReturn(pool(nearPlusFar()));
        when(composer.compose(any(), any(), any(), any(), any())).thenReturn(composed(farDays())).thenReturn(composed(goodDays()));

        ItineraryDraft d = ((PipelineResult.Done) pipeline.run(REQ, "c1", store, steps)).draft();

        assertThat(d.warnings()).noneMatch(w -> w.contains("길어요"));
    }

    @Test
    void pipeline_retryComposerFails_keepsFirstWithWarning() {
        when(collector.collect(any(), any(), any())).thenReturn(pool(nearPlusFar()));
        when(composer.compose(any(), any(), any(), any(), isNull())).thenReturn(composed(farDays()));
        when(composer.compose(any(), any(), any(), any(), argThat((String s) -> s != null)))
                .thenThrow(new AiStepException("x"));

        ItineraryDraft d = ((PipelineResult.Done) pipeline.run(REQ, "c1", store, steps)).draft();

        assertThat(d.mode()).isEqualTo("AI");
        assertThat(d.warnings()).contains("2일차 이동이 길어요");
    }

    @Test
    void pipeline_missingPlaces_becomeWarnings() {
        when(collector.collect(any(), any(), any())).thenReturn(pool(near(8)));
        when(composer.compose(any(), any(), any(), any(), any()))
                .thenReturn(composed(goodDays(), "감천문화마을", "국제시장"));

        ItineraryDraft d = ((PipelineResult.Done) pipeline.run(REQ, "c1", store, steps)).draft();

        assertThat(d.warnings()).contains("요청한 '감천문화마을'은(는) 일정에 넣지 못했어요", "요청한 '국제시장'은(는) 일정에 넣지 못했어요");
    }

    @Test
    void pipeline_missingFromRetry_isUsed_whenRetrySucceeds() {
        when(collector.collect(any(), any(), any())).thenReturn(pool(nearPlusFar()));
        when(composer.compose(any(), any(), any(), any(), isNull())).thenReturn(composed(farDays(), "첫번째"));
        when(composer.compose(any(), any(), any(), any(), argThat((String s) -> s != null)))
                .thenReturn(composed(goodDays(), "재시도"));

        ItineraryDraft d = ((PipelineResult.Done) pipeline.run(REQ, "c1", store, steps)).draft();

        assertThat(d.warnings()).contains("요청한 '재시도'은(는) 일정에 넣지 못했어요")
                .doesNotContain("요청한 '첫번째'은(는) 일정에 넣지 못했어요");
    }

    @Test
    void pipeline_missingFromFirst_kept_whenRetryFails() {
        when(collector.collect(any(), any(), any())).thenReturn(pool(nearPlusFar()));
        when(composer.compose(any(), any(), any(), any(), isNull())).thenReturn(composed(farDays(), "첫번째"));
        when(composer.compose(any(), any(), any(), any(), argThat((String s) -> s != null)))
                .thenThrow(new AiStepException("x"));

        ItineraryDraft d = ((PipelineResult.Done) pipeline.run(REQ, "c1", store, steps)).draft();

        assertThat(d.warnings()).contains("요청한 '첫번째'은(는) 일정에 넣지 못했어요");
    }

    @Test
    void pipeline_composerFails_fallsBackToSimple() {
        when(collector.collect(any(), any(), any())).thenReturn(pool(near(8)));
        when(composer.compose(any(), any(), any(), any(), any())).thenThrow(new AiStepException("x"));
        when(simple.compose(any(), any())).thenReturn(goodDays());

        ItineraryDraft d = ((PipelineResult.Done) pipeline.run(REQ, "c1", store, steps)).draft();

        assertThat(d.mode()).isEqualTo("SIMPLE");
        assertThat(d.warnings()).contains("간단 모드로 만들었어요");
    }

    @Test
    void pipeline_judgeFails_continuesAsAi() {
        when(collector.collect(any(), any(), any())).thenReturn(pool(near(8)));
        when(judge.judge(any(), any())).thenThrow(new AiStepException("x"));
        when(composer.compose(any(), any(), any(), any(), any())).thenReturn(composed(goodDays()));

        ItineraryDraft d = ((PipelineResult.Done) pipeline.run(REQ, "c1", store, steps)).draft();

        assertThat(d.mode()).isEqualTo("AI");
        assertThat(d.issues()).isEmpty();
    }

    @Test
    void pipeline_fewCandidates_warnsShort() {
        when(collector.collect(any(), any(), any())).thenReturn(pool(near(4)));
        when(composer.compose(any(), any(), any(), any(), any())).thenReturn(
                composed(List.of(new ItineraryDraft.Day(1, D, null, List.of(item(1, "P1"), item(2, "P2"))))));

        ItineraryDraft d = ((PipelineResult.Done) pipeline.run(REQ, "c1", store, steps)).draft();

        assertThat(d.warnings().stream().filter("후보가 적어 일정이 짧아요"::equals).count()).isEqualTo(1);
    }
}
