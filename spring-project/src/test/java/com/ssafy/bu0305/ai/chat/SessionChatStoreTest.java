package com.ssafy.bu0305.ai.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.mock.web.MockHttpSession;

class SessionChatStoreTest {

    private final SessionChatStore store = new SessionChatStore();

    @Test
    void conversationId_isStablePerSession() {
        MockHttpSession session = new MockHttpSession();
        assertEquals(store.conversationId(session), store.conversationId(session));
        assertTrue(!store.conversationId(session).equals(store.conversationId(new MockHttpSession())));
    }

    @Test
    void windowedChatMemory_keepsLast20InOrder() {
        MockHttpSession session = new MockHttpSession();
        ChatMemoryRepository repo = store.forSession(session);
        String id = store.conversationId(session);
        MessageWindowChatMemory memory = MessageWindowChatMemory.builder().chatMemoryRepository(repo)
                .maxMessages(20).build();
        List<Message> all = new ArrayList<>();
        for (int i = 1; i <= 34; i++) {
            all.add(i % 2 == 1 ? new UserMessage("메시지 " + i) : new AssistantMessage("메시지 " + i));
        }
        all.forEach(m -> memory.add(id, m));

        // 같은 세션의 새 저장소 객체로 다시 읽어도 같다
        List<Message> found = store.forSession(session).findByConversationId(id);
        assertEquals(20, found.size());
        assertEquals("메시지 15", found.get(0).getText());
        assertEquals("메시지 34", found.get(19).getText());
    }

    @Test
    void delete_clearsMessagesAndIgnoresOtherConversation() {
        MockHttpSession session = new MockHttpSession();
        ChatMemoryRepository repo = store.forSession(session);
        String id = store.conversationId(session);
        repo.saveAll(id, List.of(new UserMessage("안녕")));
        repo.deleteByConversationId("other");
        assertEquals(1, repo.findByConversationId(id).size());
        repo.deleteByConversationId(id);
        assertEquals(0, repo.findByConversationId(id).size());
    }
}
