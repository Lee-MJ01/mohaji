package com.ssafy.bu0305.ai.chat;

import java.util.List;

import com.ssafy.bu0305.ai.itinerary.ItineraryDraft;

/** 대화 하나의 전체 내용 (대화 정보, 메시지, 일정 초안) */
public record ConversationDetail(AiConversation conversation, List<AiMessage> messages, List<ItineraryDraft> drafts) {
}
