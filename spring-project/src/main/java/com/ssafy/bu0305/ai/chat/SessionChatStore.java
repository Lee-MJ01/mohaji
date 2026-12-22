package com.ssafy.bu0305.ai.chat;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.stereotype.Component;

import jakarta.servlet.http.HttpSession;

/** 비로그인 방문자의 대화를 세션에 보관한다 (최근 20개) */
@Component
public class SessionChatStore {

    public static final String ATTR = "AI_GUEST_CHAT";

    /** 세션에 담기는 대화 (메시지는 {역할, 내용}) */
    private static final class GuestChat implements Serializable {
        private static final long serialVersionUID = 1L;

        final String conversationId = UUID.randomUUID().toString();
        final List<String[]> messages = new ArrayList<>();
    }

    private GuestChat chat(HttpSession session) {
        synchronized (session) {
            Object chat = session.getAttribute(ATTR);
            if (chat instanceof GuestChat g) {
                return g;
            }
            GuestChat g = new GuestChat();
            session.setAttribute(ATTR, g);
            return g;
        }
    }

    /** 세션 대화의 읽기 전용 사본 */
    public record Snapshot(String conversationId, List<String[]> messages) {
    }

    /** 이 세션에 이미 대화가 있으면 그 사본을 돌려준다 (없으면 만들지 않는다) */
    public Optional<Snapshot> peek(HttpSession session) {
        synchronized (session) {
            if (session.getAttribute(ATTR) instanceof GuestChat g) {
                synchronized (g) {
                    return Optional.of(new Snapshot(g.conversationId, new ArrayList<>(g.messages)));
                }
            }
            return Optional.empty();
        }
    }

    /** 세션의 대화를 지운다 */
    public void remove(HttpSession session) {
        session.removeAttribute(ATTR);
    }

    /** 로그아웃·이전으로 제거된 대화의 비동기 답변을 다시 보관하지 않는다 */
    public boolean isCurrent(HttpSession session, String conversationId) {
        return session.getAttribute(ATTR) instanceof GuestChat g && g.conversationId.equals(conversationId);
    }

    /** 이 세션의 대화 id (없으면 만든다) */
    public String conversationId(HttpSession session) {
        return chat(session).conversationId;
    }

    /** 이 세션의 대화만 다루는 기억 저장소 */
    public ChatMemoryRepository forSession(HttpSession session) {
        GuestChat chat = chat(session);
        return new ChatMemoryRepository() {
            @Override
            public List<String> findConversationIds() {
                return List.of(chat.conversationId);
            }

            @Override
            public List<Message> findByConversationId(String conversationId) {
                List<Message> result = new ArrayList<>();
                if (chat.conversationId.equals(conversationId)) {
                    synchronized (chat) {
                        for (String[] m : chat.messages) {
                            result.add("USER".equals(m[0]) ? new UserMessage(m[1]) : new AssistantMessage(m[1]));
                        }
                    }
                }
                return result;
            }

            @Override
            public void saveAll(String conversationId, List<Message> messages) {
                if (!chat.conversationId.equals(conversationId)) {
                    return;
                }
                List<String[]> texts = DbChatMemoryRepository.textMessages(messages);
                synchronized (chat) {
                    chat.messages.clear();
                    chat.messages.addAll(texts.subList(Math.max(0, texts.size() - DbChatMemoryRepository.WINDOW),
                            texts.size()));
                }
            }

            @Override
            public void deleteByConversationId(String conversationId) {
                if (chat.conversationId.equals(conversationId)) {
                    synchronized (chat) {
                        chat.messages.clear();
                    }
                }
            }
        };
    }
}
