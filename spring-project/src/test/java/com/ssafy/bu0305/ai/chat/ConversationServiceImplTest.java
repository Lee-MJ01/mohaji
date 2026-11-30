package com.ssafy.bu0305.ai.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.ai.itinerary.ItineraryDraft;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Member;

@SpringBootTest(properties = { "enjoytrip.news.auto-crawl=false", "enjoytrip.ai.api-key=" })
@Transactional
class ConversationServiceImplTest {

    @Autowired
    ConversationService service;
    @Autowired
    AiChatMapper mapper;
    @Autowired
    DbDraftStore dbDrafts;
    @Autowired
    SessionChatStore sessionChat;
    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void members() {
        for (String id : new String[] { "aicv_u1", "aicv_u2" }) {
            jdbc.update("INSERT INTO members (user_id, user_name, user_pw, email_id, email_domain) "
                    + "VALUES (?, '대화', 'x', ?, 'test.com')", id, id);
        }
    }

    private static Member member(String id) {
        Member m = new Member();
        m.setUserId(id);
        m.setUserName(id);
        m.setRole("USER");
        return m;
    }

    private String conversation(String userId, String title) {
        String id = UUID.randomUUID().toString();
        mapper.insertConversation(new AiConversation(id, userId, title, null, null));
        return id;
    }

    @Test
    void list_ordersByUpdatedDesc() {
        String a = conversation("aicv_u1", "A");
        String b = conversation("aicv_u1", "B");
        jdbc.update("UPDATE ai_conversations SET updated_at = ? WHERE conversation_id = ?",
                LocalDateTime.now().minusDays(1), a);
        jdbc.update("UPDATE ai_conversations SET updated_at = ? WHERE conversation_id = ?",
                LocalDateTime.now(), b);
        conversation("aicv_u2", "남의 것");

        List<AiConversation> list = service.list("aicv_u1");

        assertEquals(List.of(b, a), list.stream().map(AiConversation::conversationId).toList());
    }

    @Test
    void get_otherUsersConversation_403() {
        String id = conversation("aicv_u2", "남의 것");

        ApiException e = assertThrows(ApiException.class, () -> service.get("aicv_u1", id));

        assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
        assertEquals("볼 수 없는 대화예요.", e.getMessage());
    }

    @Test
    void get_missingId_403SameMessage() {
        ApiException e = assertThrows(ApiException.class, () -> service.get("aicv_u1", UUID.randomUUID().toString()));

        assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
        assertEquals("볼 수 없는 대화예요.", e.getMessage());
    }

    @Test
    void delete_removesMessagesAndDrafts() {
        String id = conversation("aicv_u1", "지울 것");
        mapper.insertMessage(new AiMessage(null, id, "USER", "안녕", null, null));
        dbDrafts.save(new ItineraryDraft(UUID.randomUUID().toString(), id));

        service.delete("aicv_u1", id);

        assertNull(mapper.findConversation(id));
        assertEquals(0, mapper.allMessages(id).size());
        assertEquals(0, mapper.listDraftIds(id).size());
    }

    @Test
    void delete_otherUsersConversation_403_andKept() {
        String id = conversation("aicv_u2", "남의 것");

        assertThrows(ApiException.class, () -> service.delete("aicv_u1", id));

        assertNotNull(mapper.findConversation(id));
    }

    @Test
    void startOrGet_loggedIn_createsWithTitle30Chars_andChecksOwner() {
        AiConversation created = service.startOrGet(member("aicv_u1"), new MockHttpSession(), null, "가".repeat(40));

        assertEquals("가".repeat(30), created.title());
        assertEquals("aicv_u1", created.userId());
        assertEquals(created.conversationId(), service
                .startOrGet(member("aicv_u1"), new MockHttpSession(), created.conversationId(), "다음").conversationId());
        ApiException e = assertThrows(ApiException.class,
                () -> service.startOrGet(member("aicv_u2"), new MockHttpSession(), created.conversationId(), "다음"));
        assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
    }

    @Test
    void startOrGet_guest_usesSessionConversation() {
        MockHttpSession session = new MockHttpSession();

        AiConversation guest = service.startOrGet(null, session, null, "안녕하세요");

        assertEquals(sessionChat.conversationId(session), guest.conversationId());
        assertNull(guest.userId());
    }

    @Test
    void recordAssistant_savesMessageWithDraftId() {
        String id = conversation("aicv_u1", "t");
        String draftId = UUID.randomUUID().toString();
        dbDrafts.save(new ItineraryDraft(draftId, id));

        service.recordAssistant(id, "일정을 짰어요.", draftId);

        List<AiMessage> messages = mapper.allMessages(id);
        assertEquals(1, messages.size());
        assertEquals("ASSISTANT", messages.get(0).role());
        assertEquals(draftId, messages.get(0).draftId());
    }

    @Test
    void migrateGuest_movesMessagesAndDrafts_keepsIds() {
        MockHttpSession session = new MockHttpSession();
        String conversationId = sessionChat.conversationId(session);
        ChatMemoryRepository repo = sessionChat.forSession(session);
        String first = "부산 2박 3일 일정 짜줘요 " + "가".repeat(40);
        repo.saveAll(conversationId,
                List.of(new UserMessage(first), new AssistantMessage("네, 짜 봤어요."), new UserMessage("고마워요")));
        ItineraryDraft draft = new ItineraryDraft(UUID.randomUUID().toString(), conversationId);
        new SessionDraftStore(session).save(draft);

        service.migrateGuest(session, "aicv_u1");

        ConversationDetail detail = service.get("aicv_u1", conversationId);
        assertEquals(3, detail.messages().size());
        assertEquals(List.of("USER", "ASSISTANT", "USER"), detail.messages().stream().map(AiMessage::role).toList());
        assertEquals(first.substring(0, 30), detail.conversation().title());
        assertEquals(List.of(draft), detail.drafts());
        assertNull(session.getAttribute(SessionChatStore.ATTR));
        assertNull(session.getAttribute(SessionDraftStore.ATTR));
    }

    @Test
    void migrateGuest_withoutGuestChat_doesNothing() {
        service.migrateGuest(new MockHttpSession(), "aicv_u1");

        assertEquals(0, service.list("aicv_u1").size());
    }

    @Test
    void migrateGuest_linksAssistantMessageToItsDraft() {
        MockHttpSession session = new MockHttpSession();
        String conversationId = sessionChat.conversationId(session);
        ItineraryDraft draft = new ItineraryDraft(UUID.randomUUID().toString(), conversationId);
        new SessionDraftStore(session).save(draft);
        String other = UUID.randomUUID().toString();
        sessionChat.forSession(session).saveAll(conversationId, List.of(new UserMessage("부산 일정 짜줘요"),
                new AssistantMessage("짰어요.\n\n[초안 " + draft.draftId() + "] 부산 12/20~12/21"),
                new AssistantMessage("[초안 " + other + "] 없는 초안")));

        service.migrateGuest(session, "aicv_u1");

        List<AiMessage> messages = mapper.allMessages(conversationId);
        assertEquals(draft.draftId(), messages.get(1).draftId());
        assertNull(messages.get(2).draftId());
        assertNull(messages.get(0).draftId());
    }
}
