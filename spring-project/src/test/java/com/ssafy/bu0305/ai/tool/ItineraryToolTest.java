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
        when(pipeline.run(any(), any(), any(), any(), any())).thenReturn(new PipelineResult.Done(draft));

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
        when(pipeline.run(any(), any(), any(), any(), any())).thenReturn(new PipelineResult.Done(draftWithWarnings(List.of(
                "'없는장소이름123'은(는) 여행지 자료에서 찾지 못했어요", "요청한 '국제시장'은(는) 일정에 넣지 못했어요",
                "요청한 '없는장소이름123'은(는) 일정에 넣지 못했어요", "뉴스를 못 가져왔어요"))));

        String out = tool.planItinerary(req, ctx());

        assertThat(out).contains(" 넣지 못한 요청: 없는장소이름123, 국제시장 — 답에서 사용자에게 그대로 알리세요.")
                .endsWith(" (맨 앞 대괄호 번호는 내부용이라 답에 절대 쓰지 마세요.)");
    }

    @Test
    void otherWarnings_doNotAddUnplacedSentence() {
        when(pipeline.run(any(), any(), any(), any(), any())).thenReturn(
                new PipelineResult.Done(draftWithWarnings(List.of("여행지 후보를 가져오지 못했어요", "간단 모드로 만들었어요"))));

        assertThat(tool.planItinerary(req, ctx())).doesNotContain("넣지 못한 요청");
    }

    @Test
    void rejected_message_isPassedThrough() {
        when(pipeline.run(any(), any(), any(), any(), any())).thenReturn(new PipelineResult.Rejected("10일까지만 만들 수 있어요"));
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
        when(pipeline.run(any(), any(), any(), any(), any())).thenReturn(new PipelineResult.Done(draft));

        String text = tool.planItinerary(new ItineraryRequest(
                "부산", null, null, 2, null, null, null, null, null, 2), ctx());

        assertThat(text).startsWith("[초안 d1] 부산 날짜 미정 2박 3일");
        assertThat(holder.get()).isEqualTo(draft);
    }

    @Test
    void withoutChatContext_explainsInsteadOfFailing() {
        assertThat(tool.planItinerary(req, null)).contains("대화");
    }

    private static ItineraryDraft.Item place(int no, String name) {
        return new ItineraryDraft.Item(no, no, name, "관광지", "10:00", 60, "r", null);
    }

    private static ItineraryDraft dated(ItineraryDraft.Weather first, List<String> avoid) {
        return new ItineraryDraft("d1", "c1", "제주도 1박 2일", null, LocalDate.of(2027, 1, 16), LocalDate.of(2027, 1, 17), 4,
                List.of("보통 속도로 가정했어요"), "AI",
                List.of(new ItineraryDraft.Day(1, LocalDate.of(2027, 1, 16), first,
                        List.of(place(1, "하나"), place(2, "둘"), place(3, "셋"), place(4, "넷"), place(5, "다섯"),
                                place(6, "성산일출봉 [유네스코 세계자연유산]"))),
                        new ItineraryDraft.Day(2, LocalDate.of(2027, 1, 17), null, List.of(place(7, "일곱")))),
                List.of(), List.of("2일차 이동이 길어요"), null, false, "가족", "보통", "CAR", List.of(), avoid, null);
    }

    private String textOf(ItineraryDraft draft, String changes) {
        when(pipeline.run(any(), any(), any(), any(), any())).thenReturn(new PipelineResult.Done(draft, changes));
        return tool.planItinerary(req, ctx());
    }

    @Test
    void summary_hasEveryPlaceOfTheDay_andPeopleAndTransport() {
        assertThat(textOf(dated(null, null), null)).startsWith("[초안 d1] 제주도 1박 2일 1/16~1/17, 4명, 자동차, "
                + "1일차 하나·둘·셋·넷·다섯·성산일출봉, 2일차 일곱 (초안은").doesNotContain("\n");
    }

    @Test
    void confirmedDates_andWeatherOutOfRange_areStated() {
        assertThat(textOf(dated(null, null), null)).contains("날짜: 1/16~1/17 확정이에요. 날짜를 다시 묻지 마세요.",
                "예보는 오늘부터 5일 이내만 있어 반영하지 못했어요", "가정: 보통 속도로 가정했어요.", "참고: 2일차 이동이 길어요.")
                .doesNotContain("이번에 고친 내용", "뺀 음식").endsWith("(맨 앞 대괄호 번호는 내부용이라 답에 절대 쓰지 마세요.)");
        assertThat(textOf(dated(new ItineraryDraft.Weather("맑음", "sun"), null), null)).contains("날씨: 1/16 예보를 반영했어요. 나머지 날은 아직 예보가 없어요.");
    }

    @Test
    void changes_andFoodLimit_areStated() {
        assertThat(textOf(dated(null, List.of("해산물")), "바꾼 곳: 가 → 나 / 그대로 둔 곳 5곳"))
                .contains("이번에 고친 내용: 바꾼 곳: 가 → 나 / 그대로 둔 곳 5곳", "뺀 음식: 해산물", "메뉴는 자료에 없어 다 확인할 수 없으니");
    }
}
