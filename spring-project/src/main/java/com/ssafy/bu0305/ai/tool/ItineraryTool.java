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

    static final String NO_CHAT = "일정은 대화 화면에서만 만들 수 있어요.";
    static final String FAILED = "일정을 만들지 못했어요. 잠시 후 다시 해 보자고 사용자에게 안내하세요.";

    /** "'감천문화마을'은(는) 여행지 자료에서 찾지 못했어요" · "요청한 '국제시장'은(는) 일정에 넣지 못했어요" */
    private static final java.util.regex.Pattern UNPLACED = java.util.regex.Pattern
            .compile("(?:요청한 )?'(.+)'은\\(는\\) (?:여행지 자료에서 찾지|일정에 넣지) 못했어요");

    private final ItineraryPipeline pipeline;

    @Tool(name = "planItinerary", description = "여행 일정 초안을 만든다. 일정·코스·여행 계획 요청이면 반드시 이 도구를 쓴다. "
            + "region 은 항상 \"시도 + 구군\"으로 넘긴다(예: \"강원 강릉시\", \"부산 해운대구\"). 시도 전체·광역시 전체 여행이면 시도만 넘긴다(예: \"제주\"). "
            + "날짜를 모르면 묻지 말고 startDate·endDate 를 비운 채 nights(박 수)만 넣어 바로 만든다. 박 수도 모르면 비워 둔다(1박 2일로 만든다). "
            + "이동수단을 말했으면 transport 에 대중교통은 TRANSIT, 자동차는 CAR 를 넣는다. "
            + "장소나 이슈는 절대 지어내지 않고 이 도구의 결과만 쓴다. "
            + "첫 초안이든 수정이든 장소의 방문 시각을 명시했으면 refineNote 에 장소 이름과 고정 시각을 그대로 넣는다. "
            + "이미 만든 초안을 고칠 때는 baseDraftId 에 그 초안 번호, refineNote 에 고칠 내용을 넣는다. 결과에 초안 번호와 요약이 있다.")
    public String planItinerary(
            @ToolParam(description = "일정 요청. region(\"시도 + 구군\" 예: \"강원 강릉시\"), startDate·endDate(\"12/20\" 또는 \"2026-12-20\"), "
                    + "nights(박 수, 당일 0), people(인원), companions(동행), style(사용자가 직접 말한 여행 스타일만, 예: 바다·맛집. 말하지 않았으면 지어내지 말고 비운다), baseDraftId(고칠 초안 번호), refineNote(고칠 내용), "
                    + "places(사용자가 꼭 넣어 달라고 한 장소 이름 목록, 예: [\"감천문화마을\"]. 빼 달라는 장소는 넣지 않는다). 모르는 값은 비운다.") ItineraryRequest request,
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
                        request.endDate(), "nights", request.nights(), "people", request.people()),
                () -> toText(pipeline.run(request, convId, store, steps), ctx),
                out -> out.length() > 60 ? out.substring(0, 60) : out,
                e -> FAILED);
    }

    /** 경고 중 못 찾았거나 못 넣은 요청 장소가 있으면 답에서 그대로 알리라는 문장 */
    private static String unplacedNote(ItineraryDraft draft) {
        if (draft.warnings() == null) {
            return "";
        }
        java.util.Set<String> names = new java.util.LinkedHashSet<>();
        for (String w : draft.warnings()) {
            java.util.regex.Matcher m = UNPLACED.matcher(w);
            if (m.matches()) {
                names.add(m.group(1));
            }
        }
        return names.isEmpty() ? "" : " 넣지 못한 요청: " + String.join(", ", names) + " — 답에서 사용자에게 그대로 알리세요.";
    }

    private static String toText(PipelineResult result, ToolContext ctx) {
        if (result instanceof PipelineResult.Done done) {
            ItineraryDraft draft = done.draft();
            if (ctx.getContext().get(AiToolSupport.DRAFT_HOLDER) instanceof AtomicReference<?> holder) {
                @SuppressWarnings("unchecked")
                AtomicReference<ItineraryDraft> typed = (AtomicReference<ItineraryDraft>) holder;
                typed.set(draft);
            }
            return DraftSummary.of(draft) + " (초안은 화면에 보여 줬어요. 답에는 간단히 소개만 하세요.)" + unplacedNote(draft)
                    + " (맨 앞 대괄호 번호는 내부용이라 답에 절대 쓰지 마세요.)";
        }
        return ((PipelineResult.Rejected) result).message();
    }
}
