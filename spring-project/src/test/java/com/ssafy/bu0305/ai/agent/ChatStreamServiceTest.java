package com.ssafy.bu0305.ai.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.ssafy.bu0305.ai.chat.AiConversation;
import com.ssafy.bu0305.ai.chat.ConversationService;
import com.ssafy.bu0305.ai.chat.DbChatMemoryRepository;
import com.ssafy.bu0305.ai.chat.DbDraftStore;
import com.ssafy.bu0305.ai.chat.SessionChatStore;
import com.ssafy.bu0305.ai.chat.SessionDraftStore;
import com.ssafy.bu0305.ai.client.AiRateLimiter;
import com.ssafy.bu0305.ai.config.AiProperties;
import com.ssafy.bu0305.ai.dto.ChatStreamRequest;
import com.ssafy.bu0305.ai.itinerary.ItineraryDraft;
import com.ssafy.bu0305.ai.itinerary.StepListener;
import com.ssafy.bu0305.ai.room.RoomBriefingService;
import com.ssafy.bu0305.ai.scope.TravelScope;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Member;

import tools.jackson.databind.json.JsonMapper;

class ChatStreamServiceTest {

    /** 보낸 이벤트를 모으고, failOnSend 번째 send 부터 IOException 을 던지는 emitter */
    static class RecordingEmitter extends SseEmitter {
        final List<String> raw = new ArrayList<>();
        final int failOnSend;
        int sendCalls;
        boolean completed;

        RecordingEmitter(int failOnSend) {
            super(90_000L);
            this.failOnSend = failOnSend;
        }

        @Override
        public synchronized void send(SseEventBuilder builder) throws IOException {
            sendCalls++;
            if (failOnSend > 0 && sendCalls >= failOnSend) {
                throw new IOException("broken pipe");
            }
            StringBuilder sb = new StringBuilder();
            builder.build().forEach(d -> sb.append(d.getData()));
            raw.add(sb.toString());
        }

        @Override
        public synchronized void complete() {
            completed = true;
        }

        List<String> names() {
            List<String> names = new ArrayList<>();
            Pattern p = Pattern.compile("event:(\\w+)");
            for (String r : raw) {
                Matcher m = p.matcher(r);
                if (m.find()) {
                    names.add(m.group(1));
                }
            }
            return names;
        }

        String of(String name) {
            return raw.stream().filter(r -> r.contains("event:" + name + "\n")).findFirst().orElse("");
        }
    }

    ConversationService conversations = mock(ConversationService.class);
    TravelAgent agent = mock(TravelAgent.class);
    DbChatMemoryRepository dbMemory = mock(DbChatMemoryRepository.class);
    DbDraftStore dbDrafts = mock(DbDraftStore.class);
    SessionChatStore sessionChat = new SessionChatStore();
    MockHttpSession session = new MockHttpSession();
    RecordingEmitter emitter = new RecordingEmitter(0);
    AtomicInteger emitterCreated = new AtomicInteger();
    AiProperties props = new AiProperties("key", "m", 500, 6, 10);

    @BeforeEach
    void stubs() {
        when(conversations.startOrGet(any(), any(), any(), anyString())).thenAnswer(inv -> {
            Member login = inv.getArgument(0);
            String id = inv.getArgument(2);
            if (login == null) {
                return new AiConversation(sessionChat.conversationId(session), null, "제목", null, null);
            }
            return new AiConversation(id == null ? "new-conv" : id, login.getUserId(), "제목", null, null);
        });
    }

    ChatStreamService service(AiProperties p, RecordingEmitter e) {
        return new ChatStreamService(conversations, agent, dbMemory, dbDrafts, sessionChat, p, new AiRateLimiter(p),
                JsonMapper.builder().build(), Runnable::run, () -> {
                    emitterCreated.incrementAndGet();
                    return e;
                });
    }

    static Member member(String id) {
        Member m = new Member();
        m.setUserId(id);
        m.setUserName(id);
        m.setRole("USER");
        return m;
    }

    List<Message> guestMessages() {
        return sessionChat.forSession(session).findByConversationId(sessionChat.conversationId(session));
    }

    @Test
    void aiUnavailable_sendsAnswerThenDone() {
        service(new AiProperties("", "m", 500, 6, 10), emitter).stream(new ChatStreamRequest(null, "안녕"), null,
                session);

        assertThat(emitter.names()).containsExactly("conversation", "answer", "done");
        assertThat(emitter.of("answer")).contains("지금은 AI를 쓸 수 없어요. 관광지 찾기나 여행 계획에서 직접 둘러볼 수 있어요.");
        verifyNoInteractions(agent);
        assertThat(emitter.completed).isTrue();
    }

    @Test
    void guestOverSessionLimit_429BeforeStream_memberContinues() {
        when(agent.reply(any(), any(), any(), any(), any(), any())).thenReturn(new AgentReply("안녕하세요", null));
        ChatStreamService limited = new ChatStreamService(conversations, agent, dbMemory, dbDrafts, sessionChat, props,
                new AiRateLimiter(props, new com.ssafy.bu0305.config.RequestBudget(java.time.Clock.systemUTC()), 1),
                JsonMapper.builder().build(), Runnable::run, () -> {
                    emitterCreated.incrementAndGet();
                    return new RecordingEmitter(0);
                });
        limited.stream(new ChatStreamRequest(null, "안녕"), null, session);

        assertThatThrownBy(() -> limited.stream(new ChatStreamRequest(null, "또 안녕"), null, session))
                .isInstanceOf(ApiException.class).hasMessageContaining("로그인하면");
        assertThat(emitterCreated).hasValue(1);

        limited.stream(new ChatStreamRequest(null, "안녕"), member("u1"), session);
        assertThat(emitterCreated).hasValue(2);
    }

    @Test
    void newConversation_firstEventIsConversation() {
        when(agent.reply(any(), any(), any(), any(), any(), any())).thenReturn(new AgentReply("안녕하세요", null));

        service(props, emitter).stream(new ChatStreamRequest(null, "안녕"), null, session);

        assertThat(emitter.names()).containsExactly("conversation", "answer", "done");
        assertThat(emitter.of("conversation")).contains("\"id\":\"" + sessionChat.conversationId(session) + "\"")
                .contains("\"title\":\"제목\"");
    }

    @Test
    void draftCreated_eventOrder_step_draft_answer_done() {
        ItineraryDraft draft = new ItineraryDraft("d1", sessionChat.conversationId(session));
        new SessionDraftStore(session).save(draft);
        when(agent.reply(any(), any(), any(), any(), any(), any())).thenAnswer(inv -> {
            StepListener steps = inv.getArgument(5);
            steps.step("핫플을 찾는 중이에요");
            return new AgentReply("일정을 만들었어요", "d1");
        });

        service(props, emitter).stream(new ChatStreamRequest(null, "부산 12/20 일정"), null, session);

        assertThat(emitter.names()).containsExactly("conversation", "step", "draft", "answer", "done");
        assertThat(emitter.of("step")).contains("핫플을 찾는 중이에요");
        assertThat(emitter.of("draft")).contains("\"draftId\":\"d1\"");
        // 기억에는 사용자 1 + 도우미 1 (초안 요약 문단 포함), 중복 없음
        List<Message> saved = guestMessages();
        assertEquals(2, saved.size());
        assertThat(saved.get(0)).isInstanceOf(UserMessage.class);
        assertThat(saved.get(1).getText()).startsWith("일정을 만들었어요").contains("[초안 d1]");
    }

    @Test
    void answerOmitsDraftTagButMemoryKeepsTheSummary() {
        String id = "12345678-abcd-1234-abcd-123456789abc";
        new SessionDraftStore(session).save(new ItineraryDraft(id, sessionChat.conversationId(session)));
        when(agent.reply(any(), any(), any(), any(), any(), any()))
                .thenReturn(new AgentReply("[초안 " + id + "] 일정을 만들었어요", id));

        service(props, emitter).stream(new ChatStreamRequest(null, "부산 일정"), null, session);

        assertThat(emitter.of("answer")).contains("일정을 만들었어요").doesNotContain(id);
        assertThat(guestMessages().get(1).getText()).isEqualTo("일정을 만들었어요\n\n[초안 " + id + "]");
    }

    @Test
    void agentThrows_sendsErrorAndCompletes() {
        when(agent.reply(any(), any(), any(), any(), any(), any())).thenThrow(new IllegalStateException("boom"));

        service(props, emitter).stream(new ChatStreamRequest(null, "안녕"), null, session);

        assertThat(emitter.names()).containsExactly("conversation", "error");
        assertThat(emitter.of("error")).contains("답을 만들다 문제가 생겼어요. 잠시 후 다시 해 주세요.");
        assertThat(emitter.completed).isTrue();
        assertThat(guestMessages()).hasSize(1); // 사용자 메시지만
    }

    @Test
    void clientDisconnect_stopsSending_noException() {
        RecordingEmitter broken = new RecordingEmitter(2); // 첫 이벤트(conversation) 뒤 끊김
        when(agent.reply(any(), any(), any(), any(), any(), any())).thenAnswer(inv -> {
            StepListener steps = inv.getArgument(5);
            steps.step("핫플을 찾는 중이에요");
            steps.step("동선을 짜고 있어요");
            return new AgentReply("답이에요", null);
        });

        service(props, broken).stream(new ChatStreamRequest(null, "안녕"), null, session);

        assertEquals(2, broken.sendCalls); // 실패한 두 번째 이후로는 send 하지 않는다
        assertThat(broken.names()).containsExactly("conversation");
        assertThat(guestMessages().get(0).getText()).isEqualTo("안녕"); // 사용자 메시지는 남아 있다
    }

    @Test
    void clientDisconnectBeforeAgent_userMessageSaved() {
        RecordingEmitter broken = new RecordingEmitter(1);

        service(props, broken).stream(new ChatStreamRequest(null, "안녕"), null, session);

        assertEquals(1, broken.sendCalls);
        verifyNoInteractions(agent);
        assertThat(guestMessages()).extracting(Message::getText).containsExactly("안녕");
    }

    @Test
    void otherUsersConversationId_403BeforeStream() {
        when(conversations.startOrGet(any(), any(), eq("남의대화"), anyString()))
                .thenThrow(ApiException.forbidden("볼 수 없는 대화예요."));

        ApiException e = assertThrows(ApiException.class,
                () -> service(props, emitter).stream(new ChatStreamRequest("남의대화", "안녕"), member("u1"), session));

        assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
        assertEquals(0, emitterCreated.get());
        verifyNoInteractions(agent);
        verify(conversations, never()).recordUser(anyString(), anyString());
    }

    @Test
    void rateLimit_11thRequest_429() {
        when(agent.reply(any(), any(), any(), any(), any(), any())).thenReturn(new AgentReply("답", null));
        ChatStreamService svc = service(props, emitter);
        for (int i = 0; i < 10; i++) {
            svc.stream(new ChatStreamRequest(null, "안녕 " + i), null, session);
        }
        ApiException e = assertThrows(ApiException.class,
                () -> svc.stream(new ChatStreamRequest(null, "열한번째"), null, session));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, e.getStatus());
        assertEquals(10, emitterCreated.get());
    }

    @Test
    void loggedIn_historyBeforeUserSave_thenSingleAssistantSave() {
        when(dbMemory.findByConversationId("c1")).thenReturn(List.of(new UserMessage("전에"), new AssistantMessage("답")));
        when(dbDrafts.find("d9")).thenReturn(Optional.of(new ItineraryDraft("d9", "c1")));
        when(agent.reply(eq("c1"), eq("이번엔"), any(), any(), any(), any()))
                .thenReturn(new AgentReply("만들었어요", "d9"));

        service(props, emitter).stream(new ChatStreamRequest("c1", "이번엔"), member("u1"), session);

        InOrder order = inOrder(dbMemory, conversations, agent);
        order.verify(dbMemory).findByConversationId("c1");
        order.verify(conversations).recordUser("c1", "이번엔");
        order.verify(agent).reply(eq("c1"), eq("이번엔"), any(Member.class), argThat(h -> h.size() == 2), any(), any());
        verify(conversations, times(1)).recordAssistant(anyString(), anyString(), any());
        verify(conversations).recordAssistant(eq("c1"), contains("[초안 d9]"), eq("d9"));
        verify(dbMemory, never()).saveAll(anyString(), any()); // 자동 저장 경로 없음
        assertThat(emitter.names()).containsExactly("draft", "answer", "done"); // 기존 대화 id 를 보냈으므로 conversation 없음
    }

    @Test
    void roomStream_nonMember_403BeforeEmitter() {
        RoomBriefingService briefing = mock(RoomBriefingService.class);
        when(briefing.buildContextNote("r1", "u1")).thenThrow(ApiException.forbidden("들어갈 수 없는 방이에요."));
        ChatStreamService svc = new ChatStreamService(conversations, agent, dbMemory, dbDrafts, sessionChat, props,
                new AiRateLimiter(props), JsonMapper.builder().build(), briefing, Runnable::run, () -> {
                    emitterCreated.incrementAndGet();
                    return emitter;
                });

        ApiException e = assertThrows(ApiException.class,
                () -> svc.stream(new ChatStreamRequest(null, "바다 코스 짜 줘", "r1", "안녕"), member("u1"), session));

        assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
        assertEquals(0, emitterCreated.get());
        verifyNoInteractions(agent);
        verify(conversations, never()).startOrGet(any(), any(), any(), anyString());
    }

    @Test
    void roomStream_newConversation_injectsServerContextAndSavesGreeting() {
        RoomBriefingService briefing = mock(RoomBriefingService.class);
        when(briefing.buildContextNote("r1", "u1")).thenReturn("방 이름: 부산 여행. 1인 예산 30만 원.");
        when(conversations.startRoom(any(), eq("r1"), anyString()))
                .thenReturn(new AiConversation("new-conv", "u1", "제목", null, null, "r1"));
        when(agent.reply(eq("new-conv"), eq("바다 보면서 쉬고 싶어요"), any(), any(), any(), any()))
                .thenReturn(new AgentReply("부산 바다 코스로 짜 볼게요!", null));

        ChatStreamService svc = new ChatStreamService(conversations, agent, dbMemory, dbDrafts, sessionChat, props,
                new AiRateLimiter(props), JsonMapper.builder().build(), briefing, Runnable::run, () -> {
                    emitterCreated.incrementAndGet();
                    return emitter;
                });

        String longGreeting = "인사".repeat(300); // 600자 → 500자로 잘려 저장
        svc.stream(new ChatStreamRequest(null, "바다 보면서 쉬고 싶어요", "r1", longGreeting), member("u1"), session);

        InOrder order = inOrder(briefing, conversations, agent);
        order.verify(briefing).buildContextNote("r1", "u1");
        order.verify(conversations).recordAssistant(eq("new-conv"), argThat(s -> s.length() == 500), eq(null));
        order.verify(conversations).recordUser("new-conv", "바다 보면서 쉬고 싶어요");
        order.verify(agent).reply(eq("new-conv"), eq("바다 보면서 쉬고 싶어요"), any(Member.class),
                argThat(hist -> hist.size() == 2
                        && hist.get(0) instanceof SystemMessage sm
                        && sm.getText().contains("[방 상황]")
                        && sm.getText().contains("방 이름: 부산 여행. 1인 예산 30만 원.")
                        && hist.get(1) instanceof AssistantMessage am
                        && am.getText().length() == 500),
                any(), any());
    }

    @Test
    void 답변이_완성되기_전에_강퇴되면_기존_방_대화의_스트림을_종료한다() {
        RoomBriefingService briefing = mock(RoomBriefingService.class);
        when(conversations.startOrGet(any(), any(), eq("room-conv"), anyString()))
                .thenReturn(new AiConversation("room-conv", "u1", "제목", null, null, "r1"));
        when(agent.reply(any(), any(), any(), any(), any(), any())).thenAnswer(inv -> {
            org.mockito.Mockito.doThrow(ApiException.forbidden("들어갈 수 없는 방이에요."))
                    .when(briefing).requireMember("r1", "u1");
            return new AgentReply("여행방 정보", null);
        });
        ChatStreamService svc = new ChatStreamService(conversations, agent, dbMemory, dbDrafts, sessionChat, props,
                new AiRateLimiter(props), JsonMapper.builder().build(), briefing, Runnable::run, () -> emitter);

        svc.stream(new ChatStreamRequest("room-conv", "계속 알려 줘"), member("u1"), session);

        assertThat(emitter.names()).isEmpty();
        assertThat(emitter.completed).isTrue();
        verify(conversations, never()).recordAssistant(anyString(), anyString(), any());
    }

    @Test
    void clearlyOffTopic_guidesWithoutAgentOrGuestQuota() {
        when(agent.reply(any(), any(), any(), any(), any(), any())).thenReturn(new AgentReply("좋아요", null));
        List<RecordingEmitter> sent = new ArrayList<>();
        ChatStreamService limited = new ChatStreamService(conversations, agent, dbMemory, dbDrafts, sessionChat, props,
                new AiRateLimiter(props, new com.ssafy.bu0305.config.RequestBudget(java.time.Clock.systemUTC()), 1),
                JsonMapper.builder().build(), Runnable::run, () -> {
                    sent.add(new RecordingEmitter(0));
                    return sent.getLast();
                });

        limited.stream(new ChatStreamRequest(null, "파이썬으로 정렬 코드 짜 줘"), null, session);

        assertThat(sent.get(0).names()).containsExactly("conversation", "answer", "done");
        assertThat(sent.get(0).of("answer")).contains("여행 관련 질문에만 답할 수 있어요", "\"offTopic\":true");
        assertThat(guestMessages()).extracting(Message::getText)
                .containsExactly("파이썬으로 정렬 코드 짜 줘", TravelScope.OFF_TOPIC_MESSAGE);
        verifyNoInteractions(agent);

        // 하루 1번뿐인 비로그인 횟수가 그대로 남아 있다
        limited.stream(new ChatStreamRequest(null, "부산 여행 추천해 줘"), null, session);
        assertThat(sent.get(1).of("answer")).contains("좋아요", "\"offTopic\":false");
    }

    @Test
    void modelMarksOffTopic_userSeesTheGuideNotTheMark() {
        when(agent.reply(any(), any(), any(), any(), any(), any())).thenReturn(new AgentReply("[여행 외 질문]", null));

        service(props, emitter).stream(new ChatStreamRequest(null, "된장찌개 끓이는 법 알려 줘"), null, session);

        assertThat(emitter.of("answer")).contains("여행 관련 질문에만 답할 수 있어요", "\"offTopic\":true")
                .doesNotContain("여행 외 질문");
        assertThat(guestMessages().get(1).getText()).isEqualTo(TravelScope.OFF_TOPIC_MESSAGE);
    }

    @ParameterizedTest
    @ValueSource(strings = { "안녕", "고마워", "부산", "2박 3일", "더 싼 곳으로", "이번 주말 날씨 어때?", "KTX로 얼마나 걸려?", "준비물 알려 줘",
            "근처 충전소", "여행방은 어떻게 만들어요?", "부산 일정 짜 주고 파이썬 코드도 짜 줘" })
    void normalMessages_reachTheAgentAndKeepItsAnswer(String message) {
        when(agent.reply(any(), eq(message), any(), any(), any(), any())).thenReturn(new AgentReply("답이에요", null));

        service(props, emitter).stream(new ChatStreamRequest(null, message), null, session);

        assertThat(emitter.of("answer")).contains("답이에요", "\"offTopic\":false");
    }
}
