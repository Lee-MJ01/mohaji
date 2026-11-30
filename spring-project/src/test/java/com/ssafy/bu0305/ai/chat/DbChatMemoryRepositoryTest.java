package com.ssafy.bu0305.ai.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** AI 대화 저장소 : 실제 로컬 MySQL 필요, 테스트 후 롤백 */
@SpringBootTest(properties = "enjoytrip.news.auto-crawl=false")
@Transactional
class DbChatMemoryRepositoryTest {

    @Autowired
    AiChatMapper mapper;
    @Autowired
    DbChatMemoryRepository repository;
    @Autowired
    JdbcTemplate jdbc;

    private String conversationId;

    @BeforeEach
    void setUp() {
        jdbc.update("INSERT INTO members (user_id, user_name, user_pw, email_id, email_domain) "
                + "VALUES ('aichat_u1', '챗봇', 'x', 'aichat', 'test.com')");
        conversationId = UUID.randomUUID().toString();
        mapper.insertConversation(new AiConversation(conversationId, "aichat_u1", "제목", null, null));
    }

    @Test
    void saveAll_skipsToolAndSystemMessages() {
        AssistantMessage withToolCall = AssistantMessage.builder().content("")
                .toolCalls(List.of(new AssistantMessage.ToolCall("c1", "function", "search", "{}"))).build();
        ToolResponseMessage toolResult = ToolResponseMessage.builder()
                .responses(List.of(new ToolResponseMessage.ToolResponse("c1", "search", "{}"))).build();
        List<Message> messages = List.of(new SystemMessage("규칙"), new UserMessage("부산 2박 3일"), withToolCall,
                toolResult, new AssistantMessage("부산 일정을 짰어요."));

        repository.saveAll(conversationId, messages);

        List<AiMessage> saved = mapper.allMessages(conversationId);
        assertEquals(2, saved.size());
        assertEquals("USER", saved.get(0).role());
        assertEquals("부산 2박 3일", saved.get(0).content());
        assertEquals("ASSISTANT", saved.get(1).role());
        assertEquals("부산 일정을 짰어요.", saved.get(1).content());
    }

    @Test
    void findByConversationId_returnsLast20InOrder() {
        repository.saveAll(conversationId, numbered(25));

        List<Message> found = repository.findByConversationId(conversationId);

        assertEquals(20, found.size());
        assertEquals("메시지 6", found.get(0).getText());
        assertEquals("메시지 25", found.get(19).getText());
    }

    @Test
    void saveAll_isIdempotentForExistingMessages() {
        List<Message> messages = numbered(4);
        repository.saveAll(conversationId, messages);
        repository.saveAll(conversationId, messages);
        assertEquals(4, mapper.allMessages(conversationId).size());

        List<Message> grown = new ArrayList<>(messages);
        grown.add(new UserMessage("새 질문"));
        repository.saveAll(conversationId, grown);
        List<AiMessage> saved = mapper.allMessages(conversationId);
        assertEquals(5, saved.size());
        assertEquals("새 질문", saved.get(4).content());
    }

    @Test
    void windowedChatMemory_persistsEveryMessageOnceInOrder() {
        MessageWindowChatMemory memory = MessageWindowChatMemory.builder().chatMemoryRepository(repository)
                .maxMessages(20).build();
        for (Message m : numbered(34)) {
            memory.add(conversationId, m);
        }

        List<AiMessage> saved = mapper.allMessages(conversationId);
        assertEquals(34, saved.size());
        for (int i = 0; i < 34; i++) {
            assertEquals("메시지 " + (i + 1), saved.get(i).content());
        }
        assertEquals(20, repository.findByConversationId(conversationId).size());
    }

    @Test
    void deleteByConversationId_removesMessages() {
        repository.saveAll(conversationId, numbered(3));
        repository.deleteByConversationId(conversationId);
        assertEquals(0, mapper.allMessages(conversationId).size());
    }

    @Test
    void deleteMember_cascadesConversations() {
        repository.saveAll(conversationId, numbered(2));
        assertNotNull(mapper.findConversation(conversationId));

        jdbc.update("DELETE FROM members WHERE user_id = 'aichat_u1'");

        // 같은 트랜잭션에서는 MyBatis 1차 캐시가 남아 있으니 JDBC 로 직접 확인한다
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM ai_conversations WHERE conversation_id = ?",
                Integer.class, conversationId));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM ai_messages WHERE conversation_id = ?",
                Integer.class, conversationId));
    }

    /** 홀수 번째는 사용자, 짝수 번째는 도우미 */
    private List<Message> numbered(int n) {
        List<Message> list = new ArrayList<>();
        for (int i = 1; i <= n; i++) {
            String text = "메시지 " + i;
            list.add(i % 2 == 1 ? new UserMessage(text) : new AssistantMessage(text));
        }
        return list;
    }
}
