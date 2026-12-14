package com.ssafy.bu0305.controller.api;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.ssafy.bu0305.ai.agent.ChatStreamService;
import com.ssafy.bu0305.ai.chat.AiConversation;
import com.ssafy.bu0305.ai.chat.ConversationDetail;
import com.ssafy.bu0305.ai.chat.ConversationService;
import com.ssafy.bu0305.ai.dto.ChatStreamRequest;
import com.ssafy.bu0305.ai.dto.DraftAlternative;
import com.ssafy.bu0305.ai.dto.DraftSwapRequest;
import com.ssafy.bu0305.ai.itinerary.ItineraryDraft;
import com.ssafy.bu0305.ai.room.RoomBriefingService;
import com.ssafy.bu0305.auth.LoginMember;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Member;

import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** AI 대화 목록·조회·삭제와 일정 초안 조회 (회원 대화는 DB, 비회원은 세션) */
@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
public class AiChatRestController {

    private final ConversationService conversationService;
    private final ChatStreamService chatStreamService;
    private final RoomBriefingService roomBriefingService;

    /** 여행방에서 AI로 넘어왔을 때 방 상황을 분석한 첫 인사와 요약을 내려 준다 (멤버만) */
    @GetMapping("/rooms/{roomId}/briefing")
    public RoomBriefingService.Briefing roomBriefing(@PathVariable String roomId, @LoginMember Member login) {
        return roomBriefingService.briefing(roomId, login.getUserId());
    }

    /** 대화 한 턴을 SSE 로 흘려 보낸다 (conversation|step|draft|answer|done|error). 제한·소유 오류는 스트림 전에 JSON 으로 */
    @PostMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@Valid @RequestBody ChatStreamRequest req, @LoginMember(required = false) Member login,
            HttpSession session) {
        return chatStreamService.stream(req, login, session);
    }

    @GetMapping("/conversations")
    public List<AiConversation> list(@LoginMember Member login) {
        return conversationService.list(login.getUserId());
    }

    @GetMapping("/conversations/{id}")
    public ConversationDetail get(@PathVariable String id, @LoginMember Member login) {
        return conversationService.get(login.getUserId(), id);
    }

    @DeleteMapping("/conversations/{id}")
    public Map<String, String> delete(@PathVariable String id, @LoginMember Member login) {
        conversationService.delete(login.getUserId(), id);
        return Map.of("message", "대화를 지웠어요.");
    }

    @GetMapping("/drafts/{id}")
    public ItineraryDraft draft(@PathVariable String id, @LoginMember(required = false) Member login,
            HttpSession session) {
        return conversationService.getDraft(login, session, id);
    }

    /** 초안의 한 장소에 대해 근처 같은 종류 교체 후보 2~3곳을 내려 준다 (LLM 호출 없음) */
    @GetMapping("/drafts/{id}/alternatives")
    public Map<String, Object> alternatives(@PathVariable String id,
            @RequestParam int dayNo, @RequestParam int seq,
            @LoginMember(required = false) Member login, HttpSession session) {
        List<DraftAlternative> items = conversationService.getDraftAlternatives(login, session, id, dayNo, seq);
        return Map.of("items", items);
    }

    /** 초안의 한 장소를 고른 후보로 1클릭 교체한다 (LLM 호출 없음, DB·세션 갱신) */
    @PatchMapping("/drafts/{id}/items")
    public ItineraryDraft swapItem(@PathVariable String id, @Valid @RequestBody DraftSwapRequest req,
            @LoginMember(required = false) Member login, HttpSession session) {
        return conversationService.swapDraftItem(login, session, id, req.dayNo(), req.seq(), req.attractionNo());
    }

    /** 초안을 내 여행 계획으로 저장한다 (로그인 필수, 경로·교통 API 호출 없음) */
    @PostMapping("/drafts/{id}/plan")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> savePlan(@PathVariable String id, @LoginMember Member login, HttpSession session,
            @RequestBody(required = false) Map<String, String> body) {
        LocalDate startDate = parseStartDate(body == null ? null : body.get("startDate"));
        String title = body == null ? null : body.get("title");
        int planId = conversationService.saveDraftAsPlan(login, session, id, startDate, title);
        return Map.of("planId", planId, "message", "여행 계획으로 저장했어요.");
    }

    private static LocalDate parseStartDate(String value) {
        if (value == null) {
            return null;
        }
        try {
            if (value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
                return LocalDate.parse(value);
            }
        } catch (DateTimeParseException e) {
            // 달력에 없는 날짜도 같은 문구로 안내한다.
        }
        throw ApiException.badRequest("날짜 형식이 맞지 않아요.");
    }
}
