package com.ssafy.bu0305.ai.chat;

import java.util.Optional;

import com.ssafy.bu0305.ai.itinerary.ItineraryDraft;

/** 일정 초안 보관소 (로그인 회원은 DB, 비로그인은 세션) */
public interface DraftStore {

    void save(ItineraryDraft draft);

    Optional<ItineraryDraft> find(String draftId);
}
