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
    ItineraryRequest req = new ItineraryRequest("부산 해운대구", "12/20", "12/22", 2, null, null, null, null);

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
                List.of(), List.of(), null);
        when(pipeline.run(any(), any(), any(), any())).thenReturn(new PipelineResult.Done(draft));

        String out = tool.planItinerary(req, ctx());

        assertThat(out).contains("d1").contains("해운대");
        assertThat(holder.get()).isSameAs(draft);
        assertThat(steps).isNotEmpty();
    }

    @Test
    void needDate_and_rejected_messages() {
        when(pipeline.run(any(), any(), any(), any())).thenReturn(new PipelineResult.NeedDate());
        assertThat(tool.planItinerary(req, ctx())).isEqualTo("날짜가 필요해요 — 사용자에게 언제 가는지 물어보세요");
        when(pipeline.run(any(), any(), any(), any())).thenReturn(new PipelineResult.Rejected("10일까지만 만들 수 있어요"));
        assertThat(tool.planItinerary(req, ctx())).isEqualTo("10일까지만 만들 수 있어요");
        assertThat(holder.get()).isNull();
    }

    @Test
    void withoutChatContext_explainsInsteadOfFailing() {
        assertThat(tool.planItinerary(req, null)).contains("대화");
    }
}
