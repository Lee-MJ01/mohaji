package com.ssafy.bu0305.ai.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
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

    @Test
    void dbStore_roundTripsFullDraftWithDates() {
        jdbc.update("INSERT INTO members (user_id, user_name, user_pw, email_id, email_domain) "
                + "VALUES ('aidraft_u2', '초안2', 'x', 'aidraft2', 'test.com')");
        String conversationId = UUID.randomUUID().toString();
        mapper.insertConversation(new AiConversation(conversationId, "aidraft_u2", "제목", null, null));
        ItineraryDraft d = new ItineraryDraft(UUID.randomUUID().toString(), conversationId, "부산 2일",
                new ItineraryDraft.Region(6, 2, "부산 해운대구"), LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 21),
                2, List.of("2명으로 가정했어요"), "AI",
                List.of(new ItineraryDraft.Day(1, LocalDate.of(2026, 12, 20), new ItineraryDraft.Weather("맑음", "sun"),
                        List.of(new ItineraryDraft.Item(1, 10, "해운대", "관광지", "10:00", 90, "바다",
                                new ItineraryDraft.Alt(11, "아쿠아리움"))))),
                List.of(new ItineraryDraft.Issue("AVOID", "송정", "공사",
                        new ItineraryDraft.Source("NEWS", 5, "http://x", "뉴스"))),
                List.of("확인 필요"), LocalDateTime.of(2026, 11, 30, 9, 0), false);

        dbStore.save(d);

        assertEquals(d, dbStore.find(d.draftId()).orElseThrow());
    }

    @Test
    void legacyDraftJson_defaultsUndatedToFalse() throws Exception {
        String legacyBody = """
                {"draftId":"d","conversationId":"c","startDate":"2026-12-20","endDate":"2026-12-21","days":[]}
                """;
        var jackson = new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules();
        ItineraryDraft old = jackson.readValue(legacyBody, ItineraryDraft.class);

        assertFalse(old.undated());
        assertEquals(LocalDate.of(2026, 12, 20), old.startDate());
        assertEquals(LocalDate.of(2026, 12, 21), old.endDate());
    }

    private static ItineraryDraft at(String id, String conversationId, int second) {
        return new ItineraryDraft(id, conversationId, "부산", new ItineraryDraft.Region(6, null, "부산 해운대구·기장군", List.of(16, 3)), null,
                null, 3, List.of(), "AI", List.of(), List.of(), List.of(), LocalDateTime.of(2026, 12, 1, 9, 0, second), true,
                "친구들", "먹방", "CAR", List.of("감천문화마을"), List.of("해산물"), null);
    }

    @Test
    void latest_isNewestOfTheSameConversation_inBothStores() {
        jdbc.update("INSERT INTO members (user_id, user_name, user_pw, email_id, email_domain) "
                + "VALUES ('aidraft_u3', '초안3', 'x', 'aidraft3', 'test.com')");
        String mine = UUID.randomUUID().toString();
        String other = UUID.randomUUID().toString();
        mapper.insertConversation(new AiConversation(mine, "aidraft_u3", "제목", null, null));
        mapper.insertConversation(new AiConversation(other, "aidraft_u3", "제목", null, null));
        SessionDraftStore session = new SessionDraftStore(new MockHttpSession());
        // 저장 시각(초 단위)이 같아도 만든 시각으로 고른다 : 번호 순서와 반대로 만든다
        ItineraryDraft old = at("z-" + UUID.randomUUID().toString().substring(2), mine, 1);
        ItineraryDraft recent = at("a-" + UUID.randomUUID().toString().substring(2), mine, 2);
        ItineraryDraft others = at("m-" + UUID.randomUUID().toString().substring(2), other, 3);
        for (DraftStore store : List.of(dbStore, session)) {
            assertTrue(store.latest(mine).isEmpty());
            List.of(old, recent, others).forEach(store::save);
            assertEquals(recent, store.latest(mine).orElseThrow());
        }
        assertTrue(new SessionDraftStore(new MockHttpSession(), () -> false).latest(mine).isEmpty());
    }

    @Test
    void legacyBodyInDb_isReadWithNullForNewFields() {
        jdbc.update("INSERT INTO members (user_id, user_name, user_pw, email_id, email_domain) "
                + "VALUES ('aidraft_u4', '초안4', 'x', 'aidraft4', 'test.com')");
        String conversationId = UUID.randomUUID().toString();
        mapper.insertConversation(new AiConversation(conversationId, "aidraft_u4", "제목", null, null));
        String id = UUID.randomUUID().toString();
        mapper.insertDraft(id, conversationId, """
                {"draftId":"%s","conversationId":"%s","title":"부산 1박 2일","region":{"sidoCode":6,"gugunCode":null,"name":"부산"},
                 "startDate":null,"endDate":null,"people":1,"assumptions":[],"mode":"AI","days":[],"issues":[],"warnings":[],
                 "createdAt":"2026-12-01T09:00:00","undated":true}
                """.formatted(id, conversationId));

        ItineraryDraft old = dbStore.latest(conversationId).orElseThrow();

        assertEquals(1, old.people());
        assertEquals(null, old.companions());
        assertEquals(null, old.avoid());
        assertEquals(null, old.region().gugunCodes());
    }

    @Test
    void draftWithNewFields_canBeSerializedIntoSession() throws Exception {
        ItineraryDraft d = at("d", "c", 1);
        var bytes = new java.io.ByteArrayOutputStream();
        new java.io.ObjectOutputStream(bytes).writeObject(d);
        assertEquals(d, new java.io.ObjectInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray())).readObject());
    }
}
