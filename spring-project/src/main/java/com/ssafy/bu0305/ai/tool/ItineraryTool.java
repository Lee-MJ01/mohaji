package com.ssafy.bu0305.ai.tool;

import java.util.concurrent.atomic.AtomicReference;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.agent.DraftSummary;
import com.ssafy.bu0305.ai.chat.DraftStore;
import com.ssafy.bu0305.ai.itinerary.ItineraryDraft;
import com.ssafy.bu0305.ai.itinerary.ItineraryPipeline;
import com.ssafy.bu0305.ai.itinerary.ItineraryPipeline.PipelineResult;
import com.ssafy.bu0305.ai.itinerary.ItineraryRequest;
import com.ssafy.bu0305.ai.itinerary.StepListener;

import lombok.RequiredArgsConstructor;

/** 여행 일정 만들기 Tool : 서버가 정한 순서(요청 정리 → 자료 수집 → 이슈 판단 → 일정 작성 → 검증)로 초안을 만든다 */
@Component
@RequiredArgsConstructor
public class ItineraryTool {

    static final String NEED_DATE = "날짜가 필요해요 — 사용자에게 언제 가는지 물어보세요";
    static final String NO_CHAT = "일정은 대화 화면에서만 만들 수 있어요.";
    static final String FAILED = "일정을 만들지 못했어요. 잠시 후 다시 해 보자고 사용자에게 안내하세요.";

    private final ItineraryPipeline pipeline;

    @Tool(name = "planItinerary", description = "여행 일정 초안을 만든다. 일정·코스·여행 계획 요청이면 반드시 이 도구를 쓴다. "
            + "region 은 항상 \"시도 + 구군\"으로 넘긴다(예: \"강원 강릉시\", \"부산 해운대구\"). 시도 전체·광역시 전체 여행이면 시도만 넘긴다(예: \"제주\"). "
            + "날짜(startDate, endDate)가 없으면 도구를 부르지 말고 사용자에게 한 번만 물어본다. 장소나 이슈는 절대 지어내지 않고 이 도구의 결과만 쓴다. "
            + "이미 만든 초안을 고칠 때는 baseDraftId 에 그 초안 번호, refineNote 에 고칠 내용을 넣는다. 결과에 초안 번호와 요약이 있다.")
    public String planItinerary(
            @ToolParam(description = "일정 요청. region(\"시도 + 구군\" 예: \"강원 강릉시\"), startDate·endDate(\"12/20\" 또는 \"2026-12-20\"), "
                    + "people(인원), companions(동행), style(여행 스타일), baseDraftId(고칠 초안 번호), refineNote(고칠 내용). 모르는 값은 비운다.") ItineraryRequest request,
            ToolContext ctx) {
        Object drafts = ctx == null ? null : ctx.getContext().get(AiToolSupport.DRAFTS);
        Object conversationId = ctx == null ? null : ctx.getContext().get(AiToolSupport.CONVERSATION_ID);
        if (!(drafts instanceof DraftStore store) || !(conversationId instanceof String convId)) {
            return NO_CHAT;
        }
        StepListener steps = ctx.getContext().get(AiToolSupport.STEPS) instanceof StepListener s ? s : text -> {
        };
        AiToolSupport.step(ctx, "일정 만들기를 시작해요");
        return AiToolSupport.trace(ctx).record("planItinerary",
                AiToolSupport.args("region", request.region(), "startDate", request.startDate(), "endDate",
                        request.endDate(), "people", request.people()),
                () -> toText(pipeline.run(request, convId, store, steps), ctx),
                out -> out.length() > 60 ? out.substring(0, 60) : out,
                e -> FAILED);
    }

    private static String toText(PipelineResult result, ToolContext ctx) {
        if (result instanceof PipelineResult.Done done) {
            ItineraryDraft draft = done.draft();
            if (ctx.getContext().get(AiToolSupport.DRAFT_HOLDER) instanceof AtomicReference<?> holder) {
                @SuppressWarnings("unchecked")
                AtomicReference<ItineraryDraft> typed = (AtomicReference<ItineraryDraft>) holder;
                typed.set(draft);
            }
            return DraftSummary.of(draft) + " (초안은 화면에 보여 줬어요. 답에는 간단히 소개만 하세요.)";
        }
        if (result instanceof PipelineResult.NeedDate) {
            return NEED_DATE;
        }
        return ((PipelineResult.Rejected) result).message();
    }
}
