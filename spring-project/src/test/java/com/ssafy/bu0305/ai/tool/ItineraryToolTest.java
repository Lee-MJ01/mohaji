package com.ssafy.bu0305.ai.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;

import com.ssafy.bu0305.ai.chat.DraftStore;
import com.ssafy.bu0305.ai.itinerary.ItineraryDraft;
import com.ssafy.bu0305.ai.itinerary.ItineraryPipeline;
import com.ssafy.bu0305.ai.itinerary.ItineraryPipeline.PipelineResult;
import com.ssafy.bu0305.ai.itinerary.ItineraryRequest;
import com.ssafy.bu0305.ai.itinerary.StepListener;

class ItineraryToolTest {

    ItineraryPipeline pipeline = mock(ItineraryPipeline.class);
    ItineraryTool tool = new ItineraryTool(pipeline);
    List<String> steps = new ArrayList<>();
    AtomicReference<ItineraryDraft> holder = new AtomicReference<>();
    ItineraryRequest req = new ItineraryRequest("부산 해운대구", "12/20", "12/22", 2, null, null, null, null, null, null);

    ToolContext ctx() {
        StepListener listener = steps::add;
        return new ToolContext(Map.of(AiToolSupport.STEPS, listener, AiToolSupport.DRAFTS, mock(DraftStore.class),
                AiToolSupport.CONVERSATION_ID, "c1", AiToolSupport.DRAFT_HOLDER, holder));
    }

    @Test
    void done_returnsSummaryWithDraftId_andHoldsDraft() {
        ItineraryDraft draft = new ItineraryDraft("d1", "c1", "부산 2박 3일", null, LocalDate.of(2026, 12, 20),
                LocalDate.of(2026, 12, 22), 2, List.of(), "AI",
                List.of(new ItineraryDraft.Day(1, LocalDate.of(2026, 12, 20), null,
                        List.of(new ItineraryDraft.Item(1, 1, "해운대", "관광지", "10:00", 60, "r", null)))),
                List.of(), List.of(), null, false);
        when(pipeline.run(any(), any(), any(), any())).thenReturn(new PipelineResult.Done(draft));

        String out = tool.planItinerary(req, ctx());

        assertThat(out).contains("d1").contains("해운대");
        assertThat(holder.get()).isSameAs(draft);
        assertThat(steps).isNotEmpty();
    }

    private ItineraryDraft draftWithWarnings(List<String> warnings) {
        return new ItineraryDraft("d1", "c1", "부산 2박 3일", null, LocalDate.of(2026, 12, 20),
                LocalDate.of(2026, 12, 22), 2, List.of(), "AI",
                List.of(new ItineraryDraft.Day(1, LocalDate.of(2026, 12, 20), null,
                        List.of(new ItineraryDraft.Item(1, 1, "해운대", "관광지", "10:00", 60, "r", null)))),
                List.of(), warnings, null, false);
    }

    @Test
    void unplacedRequests_areAppendedToResult() {
        when(pipeline.run(any(), any(), any(), any())).thenReturn(new PipelineResult.Done(draftWithWarnings(List.of(
                "'없는장소이름123'은(는) 여행지 자료에서 찾지 못했어요", "요청한 '국제시장'은(는) 일정에 넣지 못했어요",
                "요청한 '없는장소이름123'은(는) 일정에 넣지 못했어요", "뉴스를 못 가져왔어요"))));

        String out = tool.planItinerary(req, ctx());

        assertThat(out).contains(" 넣지 못한 요청: 없는장소이름123, 국제시장 — 답에서 사용자에게 그대로 알리세요.")
                .endsWith(" (맨 앞 대괄호 번호는 내부용이라 답에 절대 쓰지 마세요.)");
    }

    @Test
    void otherWarnings_doNotAddUnplacedSentence() {
        when(pipeline.run(any(), any(), any(), any())).thenReturn(
                new PipelineResult.Done(draftWithWarnings(List.of("여행지 후보를 가져오지 못했어요", "간단 모드로 만들었어요"))));

        assertThat(tool.planItinerary(req, ctx())).doesNotContain("넣지 못한 요청");
    }

    @Test
    void rejected_message_isPassedThrough() {
        when(pipeline.run(any(), any(), any(), any())).thenReturn(new PipelineResult.Rejected("10일까지만 만들 수 있어요"));
        assertThat(tool.planItinerary(req, ctx())).isEqualTo("10일까지만 만들 수 있어요");
        assertThat(holder.get()).isNull();
    }

    @Test
    void undatedDraft_isShownWithDurationInsteadOfCalendarDates() {
        ItineraryDraft draft = new ItineraryDraft("d1", "c1", "부산 2박 3일",
                new ItineraryDraft.Region(6, null, "부산"), null, null, 2, List.of(), "AI",
                java.util.stream.IntStream.rangeClosed(1, 3)
                        .mapToObj(n -> new ItineraryDraft.Day(n, null, null, List.of())).toList(),
                List.of(), List.of(), null, true);
        when(pipeline.run(any(), any(), any(), any())).thenReturn(new PipelineResult.Done(draft));

        String text = tool.planItinerary(new ItineraryRequest(
                "부산", null, null, 2, null, null, null, null, null, 2), ctx());

        assertThat(text).startsWith("[초안 d1] 부산 날짜 미정 2박 3일");
        assertThat(holder.get()).isEqualTo(draft);
    }

    @Test
    void withoutChatContext_explainsInsteadOfFailing() {
        assertThat(tool.planItinerary(req, null)).contains("대화");
    }
}
