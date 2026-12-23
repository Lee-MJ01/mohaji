package com.ssafy.bu0305.ai.chat;

import java.util.Optional;

import com.ssafy.bu0305.ai.itinerary.ItineraryDraft;

/** 일정 초안 보관소 (로그인 회원은 DB, 비로그인은 세션) */
public interface DraftStore {

    void save(ItineraryDraft draft);

    /** 기존 초안 내용을 덮어쓴다 (장소 1클릭 교체 등) */
    default void update(ItineraryDraft draft) {
        save(draft);
    }

    Optional<ItineraryDraft> find(String draftId);

    /** 이 대화에서 가장 최근에 만든 초안 (초안 번호를 모르고 고쳐 달라고 할 때 기준으로 쓴다) */
    default Optional<ItineraryDraft> latest(String conversationId) {
        return Optional.empty();
    }
}
