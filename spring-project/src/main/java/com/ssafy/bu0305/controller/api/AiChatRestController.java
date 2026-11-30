package com.ssafy.bu0305.controller.api;

import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.bu0305.ai.chat.AiConversation;
import com.ssafy.bu0305.ai.chat.ConversationDetail;
import com.ssafy.bu0305.ai.chat.ConversationService;
import com.ssafy.bu0305.ai.itinerary.ItineraryDraft;
import com.ssafy.bu0305.auth.LoginMember;
import com.ssafy.bu0305.model.dto.Member;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;

/** AI 대화 목록·조회·삭제와 일정 초안 조회 (회원 대화는 DB, 비회원은 세션) */
@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
public class AiChatRestController {

    private final ConversationService conversationService;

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
}
