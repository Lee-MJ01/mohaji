package com.ssafy.bu0305.ai.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.ai.itinerary.ItineraryDraft;

@SpringBootTest(properties = "enjoytrip.news.auto-crawl=false")
@Transactional
class DraftStoreTest {

    @Autowired
    AiChatMapper mapper;
    @Autowired
    DbDraftStore dbStore;
    @Autowired
    JdbcTemplate jdbc;

    @Test
    void sessionStore_keepsLatest5() {
        SessionDraftStore store = new SessionDraftStore(new MockHttpSession());
        List<ItineraryDraft> drafts = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            ItineraryDraft d = new ItineraryDraft(UUID.randomUUID().toString(), "guest");
            drafts.add(d);
            store.save(d);
        }

        assertTrue(store.find(drafts.get(0).draftId()).isEmpty());
        assertTrue(store.find(drafts.get(1).draftId()).isPresent());
        assertTrue(store.find(drafts.get(5).draftId()).isPresent());
    }

    @Test
    void sessionStore_sharesDraftsWithinSameSession() {
        MockHttpSession session = new MockHttpSession();
        ItineraryDraft d = new ItineraryDraft(UUID.randomUUID().toString(), "guest");
        new SessionDraftStore(session).save(d);
        assertEquals(d, new SessionDraftStore(session).find(d.draftId()).orElseThrow());
    }

    @Test
    void dbStore_roundTripsThroughJson() {
        jdbc.update("INSERT INTO members (user_id, user_name, user_pw, email_id, email_domain) "
                + "VALUES ('aidraft_u1', '초안', 'x', 'aidraft', 'test.com')");
        String conversationId = UUID.randomUUID().toString();
        mapper.insertConversation(new AiConversation(conversationId, "aidraft_u1", "제목", null, null));
        ItineraryDraft d = new ItineraryDraft(UUID.randomUUID().toString(), conversationId);

        dbStore.save(d);

        assertEquals(d, dbStore.find(d.draftId()).orElseThrow());
        assertTrue(dbStore.find("no-such-draft").isEmpty());
        assertEquals(List.of(d.draftId()), mapper.listDraftIds(conversationId));
    }
}
