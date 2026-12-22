package com.ssafy.bu0305.ai.chat;

import java.time.LocalDate;
import java.util.List;

import com.ssafy.bu0305.ai.dto.DraftAlternative;
import com.ssafy.bu0305.ai.itinerary.ItineraryDraft;
import com.ssafy.bu0305.model.dto.Member;

import jakarta.servlet.http.HttpSession;

/** AI 대화 목록·조회·삭제와 로그인 시 비회원 대화 이전 */
public interface ConversationService {

    /**
     * 로그인: id 가 없으면 새 대화(제목은 첫 메시지 앞 30자), 있으면 본인 대화인지 확인한다.
     * 비로그인: 세션의 대화를 돌려준다.
     */
    AiConversation startOrGet(Member login, HttpSession session, String conversationId, String firstMessage);

    /** 호출자가 방 멤버임을 확인한 뒤 방에 연결된 대화를 만든다 */
    AiConversation startRoom(Member login, String roomId, String firstMessage);

    List<AiConversation> list(String userId);

    /** 본인 대화가 아니거나 없으면 같은 403 */
    ConversationDetail get(String userId, String conversationId);

    void delete(String userId, String conversationId);

    /** 로그인 직후, 세션에 있던 비회원 대화·초안을 계정으로 옮기고 세션에서 지운다 */
    void migrateGuest(HttpSession session, String userId);

    /** 사용자 메시지를 저장한다 (회원 대화만. 답을 기다리는 동안 끊겨도 남도록 답변 전에 부른다) */
    void recordUser(String conversationId, String text);

    /** 도우미 답변을 저장한다 (일정 초안과 함께 만든 경우 draftId). 회원 대화만 저장한다 */
    void recordAssistant(String conversationId, String text, String draftId);

    /** 로그인: 본인 대화의 초안 / 비로그인: 세션 초안. 아니면 403 */
    ItineraryDraft getDraft(Member login, HttpSession session, String draftId);

    /** 초안을 내 여행 계획으로 저장하고 planId 를 돌려준다 (접근 검사는 getDraft 와 같다. 경로·교통 API 는 부르지 않는다) */
    default int saveDraftAsPlan(Member login, HttpSession session, String draftId, LocalDate startDate) {
        return saveDraftAsPlan(login, session, draftId, startDate, null);
    }

    int saveDraftAsPlan(Member login, HttpSession session, String draftId, LocalDate startDate, String planTitle);

    /** 초안의 특정 장소와 근처 같은 종류 교체 후보 2~3곳을 돌려준다 (LLM 호출 없음) */
    List<DraftAlternative> getDraftAlternatives(Member login, HttpSession session, String draftId, int dayNo, int seq);

    /** 초안의 특정 장소를 새 관광지로 1클릭 교체하고 저장한 뒤 갱신된 초안을 돌려준다 (LLM 호출 없음) */
    ItineraryDraft swapDraftItem(Member login, HttpSession session, String draftId, int dayNo, int seq,
            int attractionNo);
}
