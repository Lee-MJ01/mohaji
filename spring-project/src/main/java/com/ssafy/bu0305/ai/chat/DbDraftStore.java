package com.ssafy.bu0305.ai.chat;

import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.itinerary.ItineraryDraft;

import tools.jackson.databind.json.JsonMapper;

/** 일정 초안을 JSON 으로 DB 에 저장한다 (대화가 먼저 있어야 한다) */
@Component
public class DbDraftStore implements DraftStore {

    private final AiChatMapper mapper;
    private final JsonMapper json;

    public DbDraftStore(AiChatMapper mapper, JsonMapper json) {
        this.mapper = mapper;
        this.json = json;
    }

    @Override
    public void save(ItineraryDraft draft) {
        mapper.insertDraft(draft.draftId(), draft.conversationId(), json.writeValueAsString(draft));
    }

    @Override
    public void update(ItineraryDraft draft) {
        mapper.updateDraft(draft.draftId(), json.writeValueAsString(draft));
    }

    @Override
    public Optional<ItineraryDraft> find(String draftId) {
        Map<String, Object> row = mapper.findDraft(draftId);
        if (row == null) {
            return Optional.empty();
        }
        return Optional.of(json.readValue((String) row.get("body"), ItineraryDraft.class));
    }
}
