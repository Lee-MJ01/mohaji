package com.ssafy.bu0305.ai.chat;

import java.util.ArrayList;
import java.util.List;

import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.stereotype.Component;

/**
 * 로그인 회원의 대화를 DB 에 저장하는 AI 기억 저장소.
 * 사용자·도우미의 글만 저장한다 (시스템·도구 메시지, 도구 호출만 있는 도우미 메시지는 저장하지 않는다).
 */
@Component
public class DbChatMemoryRepository implements ChatMemoryRepository {

    /** AI 에게 다시 넘기는 최근 메시지 수 */
    static final int WINDOW = 20;

    private final AiChatMapper mapper;

    public DbChatMemoryRepository(AiChatMapper mapper) {
        this.mapper = mapper;
    }

    /** 대화 목록은 회원별 화면(AiChatMapper.listConversations)에서 다룬다. 전체 목록은 쓰지 않는다 */
    @Override
    public List<String> findConversationIds() {
        return List.of();
    }

    @Override
    public List<Message> findByConversationId(String conversationId) {
        List<Message> result = new ArrayList<>();
        for (AiMessage m : mapper.recentMessages(conversationId, WINDOW)) {
            result.add("USER".equals(m.role()) ? new UserMessage(m.content()) : new AssistantMessage(m.content()));
        }
        return result;
    }

    /** 이미 저장된 개수보다 뒤에 있는 메시지만 새로 저장한다 */
    @Override
    public void saveAll(String conversationId, List<Message> messages) {
        List<String[]> texts = textMessages(messages);
        int stored = mapper.allMessages(conversationId).size();
        if (texts.size() <= stored) {
            return;
        }
        for (String[] t : texts.subList(stored, texts.size())) {
            mapper.insertMessage(new AiMessage(null, conversationId, t[0], t[1], null, null));
        }
        mapper.touchConversation(conversationId);
    }

    @Override
    public void deleteByConversationId(String conversationId) {
        mapper.deleteMessages(conversationId);
    }

    /** 저장 대상(사용자 글, 글이 있는 도우미 답변)만 {역할, 내용} 으로 추린다 */
    static List<String[]> textMessages(List<Message> messages) {
        List<String[]> result = new ArrayList<>();
        for (Message m : messages) {
            String text = m.getText();
            if (text == null || text.isBlank()) {
                continue;
            }
            if (m.getMessageType() == MessageType.USER) {
                result.add(new String[] { "USER", text });
            } else if (m.getMessageType() == MessageType.ASSISTANT
                    && !(m instanceof AssistantMessage a && a.hasToolCalls())) {
                result.add(new String[] { "ASSISTANT", text });
            }
        }
        return result;
    }
}
