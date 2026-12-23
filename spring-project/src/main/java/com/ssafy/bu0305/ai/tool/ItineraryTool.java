package com.ssafy.bu0305.ai.tool;

import java.time.format.DateTimeFormatter;
import java.util.List;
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

    private static final DateTimeFormatter MD = DateTimeFormatter.ofPattern("M/d");

    private final ItineraryPipeline pipeline;

    @Tool(name = "planItinerary", description = "여행 일정 초안을 만들거나 이미 만든 초안을 고친다. 일정·코스·여행 계획 요청이면 반드시 이 도구를 쓴다. "
            + "[새 일정] region 은 항상 \"시도 + 구군\"으로 넘긴다(예: \"강원 강릉시\", \"부산 해운대구\"). 시도 전체·광역시 전체 여행이면 시도만 넘긴다(예: \"제주\"). "
            + "한 시도 안의 구군 여러 곳이면 쉼표로 모두 적는다(예: \"부산 해운대구, 기장군\"). "
            + "시도가 다른 도시를 옮겨 다니면 dayRegions 에 일차 순서대로 반드시 채운다(예: \"1일차 서울, 2일차 부산, 3일차 서울\" → [\"서울\",\"부산\",\"서울\"], "
            + "\"부산 1박 제주 1박\" → [\"부산\",\"제주\",\"제주\"], \"전주에서 하루 놀고 다음날 여수\" → [\"전북 전주시\",\"전남 여수시\"]). "
            + "출발지(집)는 넣지 않는다: \"서울에서 출발해 부산 2박 3일\"은 부산만 적는다. "
            + "날짜를 모르면 묻지 말고 startDate·endDate 를 비운 채 nights(박 수)만 넣어 바로 만든다. 박 수도 모르면 비워 둔다(1박 2일로 만든다). "
            + "[수정] baseDraftId 에 고칠 초안 번호, refineNote 에 사용자가 한 말을 일차·장소·시간대까지 그대로 넣고, 나머지 칸은 이번에 새로 말한 값만 넣는다. "
            + "고칠 때 일부 날의 도시가 바뀌면 dayRegions 에 모든 일차의 도시를 적는다. "
            + "비워 둔 지역·날짜·인원·동행·스타일·이동수단은 기존 초안의 값을 그대로 쓰고, 말하지 않은 장소와 날도 그대로 남는다. "
            + "지역을 넓힐 때는 기존 구군도 함께 적는다. 처음부터 다시 짜 달라고 할 때만 rebuild 를 true 로 준다. "
            + "장소나 이슈는 절대 지어내지 않고 이 도구의 결과만 쓴다. "
            + "첫 초안이든 수정이든 장소의 방문 시각을 명시했으면 refineNote 에 장소 이름과 고정 시각을 그대로 넣는다. "
            + "결과에 초안 번호와 요약, 도시 이동편, 날짜·날씨 상태, 고친 내용이 있다.")
    public String planItinerary(
            @ToolParam(description = "일정 요청. 모르는 값은 비운다. region(\"시도 + 구군\" 예: \"강원 강릉시\"), startDate·endDate(\"12/20\" 또는 \"2026-12-20\"), "
                    + "nights(박 수, 당일 0), people(사용자가 말한 인원 숫자만. 숫자를 말하지 않았으면 비운다. 혼자는 1), "
                    + "companions(동행을 말한 그대로, 예: \"친구들\", \"부모님\"), style(사용자가 직접 말한 여행 스타일만, 예: 바다·맛집·먹방. 말하지 않았으면 지어내지 말고 비운다), "
                    + "transport(대중교통은 TRANSIT, 자동차는 CAR), baseDraftId(고칠 초안 번호), refineNote(고칠 내용. 인원이 바뀌면 인원도 적는다), "
                    + "places(꼭 넣어 달라고 한 장소의 고유한 이름 목록, 예: [\"감천문화마을\"]. 빼 달라는 장소나 \"부산 여행 장소\" 같은 일반 말은 넣지 않는다), "
                    + "wants(이름 없이 종류로 부탁한 곳을 지역과 함께, 예: [\"애월 카페\"], [\"저녁 먹을 데\"], [\"야경 볼 곳\"]), "
                    + "avoid(못 먹거나 빼 달라는 음식 종류, 예: [\"해산물\"]), rebuild(기존 초안을 버리고 처음부터 다시 짤 때만 true), "
                    + "dayRegions(시도가 다른 여러 도시를 옮겨 다니면 일차 순서대로 반드시 채운다. 예: [\"서울\",\"부산\",\"서울\"], [\"부산\",\"제주\",\"제주\"], [\"전북 전주시\",\"전남 여수시\"]. 출발지(집)는 넣지 않는다. 고칠 때 도시가 바뀌면 모든 일차의 도시를 적는다).") ItineraryRequest request,
            ToolContext ctx) {
        Object drafts = ctx == null ? null : ctx.getContext().get(AiToolSupport.DRAFTS);
        Object conversationId = ctx == null ? null : ctx.getContext().get(AiToolSupport.CONVERSATION_ID);
        if (!(drafts instanceof DraftStore store) || !(conversationId instanceof String convId)) {
            return NO_CHAT;
        }
        StepListener steps = ctx.getContext().get(AiToolSupport.STEPS) instanceof StepListener s ? s : text -> {
        };
        String message = ctx.getContext().get(AiToolSupport.USER_MESSAGE) instanceof String m ? m : null;
        AiToolSupport.step(ctx, "일정 만들기를 시작해요");
        return AiToolSupport.trace(ctx).record("planItinerary",
                AiToolSupport.args("region", request.region(), "dayRegions", request.dayRegions(), "startDate",
                        request.startDate(), "endDate", request.endDate(), "nights", request.nights(), "people",
                        request.people(), "wants", request.wants(), "avoid", request.avoid()),
                () -> toText(pipeline.run(request, convId, store, steps, message), ctx),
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

    /** 이번에 고친 내용. 답이 고치지 않은 것을 고쳤다고 하지 않게 실제 차이만 적는다 */
    private static String changesNote(String changes) {
        return changes == null || changes.isBlank() ? ""
                : " 이번에 고친 내용: " + changes + " (여기 없는 것은 바뀌지 않았으니 바꿨다고 말하지 마세요).";
    }

    private static String dateNote(ItineraryDraft draft, String changes) {
        if (draft.startDate() != null && draft.endDate() != null) {
            return " 날짜: " + draft.startDate().format(MD) + "~" + draft.endDate().format(MD)
                    + " 확정이에요. 날짜를 다시 묻지 마세요.";
        }
        if (draft.undated() && changes != null && !changes.isBlank()) {
            return " 날짜: 아직 미정이에요. 처음 만들 때 이미 안내했으니 날짜를 알려 달라는 말은 되풀이하지 마세요.";
        }
        return draft.undated() ? " 날짜: 아직 미정이에요. 저장할 때 고를 수 있어요." : "";
    }

    private static String weatherNote(ItineraryDraft draft) {
        if (draft.startDate() == null || draft.days() == null) {
            return draft.undated() ? " 날씨: 날짜가 없어 반영하지 않았어요." : "";
        }
        String dates = draft.days().stream().filter(d -> d.weather() != null && d.date() != null)
                .map(d -> d.date().format(MD)).collect(java.util.stream.Collectors.joining(", "));
        if (dates.isEmpty()) {
            boolean failed = draft.warnings() != null && draft.warnings().stream().anyMatch(w -> w.startsWith("날씨 정보를"));
            return failed ? " 날씨: 예보를 가져오지 못해 반영하지 못했어요."
                    : " 날씨: 예보는 오늘부터 5일 이내만 있어 반영하지 못했어요. 반영했다고 말하지 마세요.";
        }
        boolean all = draft.days().stream().allMatch(d -> d.weather() != null);
        return " 날씨: " + dates + " 예보를 반영했어요." + (all ? "" : " 나머지 날은 아직 예보가 없어요.");
    }

    private static String avoidNote(ItineraryDraft draft) {
        return draft.avoid() == null || draft.avoid().isEmpty() ? ""
                : " 뺀 음식: " + String.join(", ", draft.avoid())
                        + " — 식당 이름으로만 걸렀고 메뉴는 자료에 없어 다 확인할 수 없으니, 가기 전에 메뉴를 확인하라고 알리세요.";
    }

    private static String assumptionNote(ItineraryDraft draft) {
        List<String> guessed = draft.assumptions() == null ? List.of()
                : draft.assumptions().stream().filter(a -> !a.startsWith("날짜는 아직")).toList();
        return guessed.isEmpty() ? "" : " 가정: " + String.join(", ", guessed) + ".";
    }

    /** 넣지 못한 요청 말고 답에서 알릴 만한 경고 (이동 거리·시간 부족 등) */
    private static String otherNote(ItineraryDraft draft) {
        List<String> rest = draft.warnings() == null ? List.of()
                : draft.warnings().stream().filter(w -> !UNPLACED.matcher(w).matches()).limit(4).toList();
        return rest.isEmpty() ? "" : " 참고: " + String.join(", ", rest) + ".";
    }

    /** 여러 도시 이동편 안내. 답에서 꼭 한 줄 알리고, 참고 시간표·어림값이면 예매 전 확인을 안내하게 한다 */
    private static String movesNote(ItineraryDraft draft) {
        if (draft.moves() == null || draft.moves().isEmpty()) {
            return "";
        }
        boolean needsCheck = false;
        java.util.List<String> items = new java.util.ArrayList<>(draft.moves().size());
        for (ItineraryDraft.Move m : draft.moves()) {
            needsCheck |= m.reference() || m.estimated();
            items.add(formatMove(m));
        }
        return " 도시 이동: " + String.join(", ", items)
                + " — 답에서 도시 이동편을 꼭 한 줄 알리세요."
                + (needsCheck ? " 참고 시간표나 어림값이 있으니 예매 전에 실제 시간표를 확인하라고 말하세요." : "");
    }

    private static String formatMove(ItineraryDraft.Move m) {
        String prefix = m.dayNo() + "일차 " + m.from() + "→" + m.to() + " ";
        if (m.estimated()) {
            String kind = "AIR".equals(m.mode()) ? "비행기 " : "CAR".equals(m.mode()) ? "자동차 " : "";
            return prefix + kind + "약 " + durationText(m.minutes()) + "(어림값, 시간표는 확인 필요)";
        }
        String label = m.carrier() != null && !m.carrier().isBlank() ? m.carrier() : modeLabel(m.mode());
        String dep = (m.depTime() == null ? "" : m.depTime())
                + (m.depName() != null && !m.depName().isBlank() ? " " + m.depName() : "") + " 출발";
        String arr = (m.arrTime() == null ? "" : m.arrTime())
                + (m.arrName() != null && !m.arrName().isBlank() ? " " + m.arrName() : "") + " 도착";
        java.util.List<String> details = new java.util.ArrayList<>();
        if (m.minutes() != null && m.minutes() > 0) {
            details.add(durationText(m.minutes()));
        }
        if (m.fare() != null && m.fare() > 0) {
            details.add(String.format("%,d원", m.fare()));
        }
        if (m.reference()) {
            details.add("참고 시간표");
        }
        return prefix + label + " " + dep.trim() + " → " + arr.trim()
                + (details.isEmpty() ? "" : "(" + String.join(", ", details) + ")");
    }

    private static String modeLabel(String mode) {
        if (mode == null) {
            return "대중교통";
        }
        return switch (mode) {
            case "TRAIN" -> "열차";
            case "EXPRESS" -> "고속버스";
            case "INTERCITY" -> "시외버스";
            case "AIR" -> "비행기";
            case "CAR" -> "자동차";
            default -> "대중교통";
        };
    }

    private static String durationText(Integer minutes) {
        if (minutes == null || minutes <= 0) {
            return "시간 미정";
        }
        int h = minutes / 60;
        int m = minutes % 60;
        if (h > 0 && m > 0) {
            return h + "시간 " + m + "분";
        }
        return h > 0 ? h + "시간" : m + "분";
    }

    private static String toText(PipelineResult result, ToolContext ctx) {
        if (result instanceof PipelineResult.Done done) {
            ItineraryDraft draft = done.draft();
            if (ctx.getContext().get(AiToolSupport.DRAFT_HOLDER) instanceof AtomicReference<?> holder) {
                @SuppressWarnings("unchecked")
                AtomicReference<ItineraryDraft> typed = (AtomicReference<ItineraryDraft>) holder;
                typed.set(draft);
            }
            return DraftSummary.of(draft) + " (초안은 화면에 보여 줬어요. 답에는 간단히 소개만 하세요.)"
                    + changesNote(done.changes()) + movesNote(draft) + dateNote(draft, done.changes())
                    + weatherNote(draft) + avoidNote(draft) + assumptionNote(draft) + unplacedNote(draft)
                    + otherNote(draft) + " (맨 앞 대괄호 번호는 내부용이라 답에 절대 쓰지 마세요.)";
        }
        return ((PipelineResult.Rejected) result).message();
    }
}
