package com.ssafy.bu0305.taste;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;

import com.ssafy.bu0305.ai.config.AiProperties;

class TasteAiExplainerTest {

    static final AiProperties ON = new AiProperties("test-key", "m", 500, 6, 10);
    static final AiProperties OFF = new AiProperties("", "m", 500, 6, 10);

    AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-10T00:00:00Z"));
    Clock clock = new Clock() {
        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now.get();
        }
    };

    static GroupTaste.Result group() {
        Map<TasteAxis, Integer> a = new EnumMap<>(TasteAxis.class);
        Map<TasteAxis, Integer> b = new EnumMap<>(TasteAxis.class);
        for (TasteAxis axis : TasteAxis.values()) {
            a.put(axis, 0);
            b.put(axis, 0);
        }
        a.put(TasteAxis.NATURE, 100);
        b.put(TasteAxis.NATURE, 80);
        a.put(TasteAxis.ACTIVE, 100);
        b.put(TasteAxis.ACTIVE, -100);
        return GroupTaste.of(List.of(a, b));
    }

    static List<TasteAiExplainer.PlaceInfo> places() {
        return List.of(
                new TasteAiExplainer.PlaceInfo(1, "성산일출봉", "제주", List.of("#자연")),
                new TasteAiExplainer.PlaceInfo(2, "광안리", "부산", List.of()));
    }

    private static ChatClient clientReturning(String text) {
        ChatModel model = mock(ChatModel.class);
        when(model.getOptions()).thenReturn(ChatOptions.builder().build());
        when(model.call(any(Prompt.class)))
                .thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage(text)))));
        return ChatClient.create(model);
    }

    @Test
    void 키가_없으면_규칙_문장() {
        ChatClient client = mock(ChatClient.class);
        TasteAiExplainer ex = new TasteAiExplainer(OFF, client, clock);
        TasteAiExplainer.Explanation r = ex.explain("r1", "ALL", group(), places());
        assertFalse(r.ai());
        assertTrue(r.summary().contains("자연"), r.summary());
        assertEquals("제주에서 자연 취향에 잘 맞는 곳이에요.", r.reasons().get(1));
        assertEquals("부산에서 여러 취향에 무난하게 어울리는 곳이에요.", r.reasons().get(2));
        verifyNoInteractions(client);
    }

    @Test
    void 모델_응답을_읽고_빠뜨린_장소는_규칙_문장으로_채운다() {
        String raw = "네, 여기 있어요 {\"summary\":\"우리 방은 자연을 좋아해요.\",\"reasons\":[{\"no\":1,\"text\":\"바다와 일출을 볼 수 있어요.\"},{\"no\":99,\"text\":\"없는 장소\"}]} 끝";
        TasteAiExplainer ex = new TasteAiExplainer(ON, clientReturning(raw), clock);
        TasteAiExplainer.Explanation r = ex.explain("r1", "ALL", group(), places());
        assertTrue(r.ai());
        assertEquals("우리 방은 자연을 좋아해요.", r.summary());
        assertEquals("바다와 일출을 볼 수 있어요.", r.reasons().get(1));
        assertEquals("부산에서 여러 취향에 무난하게 어울리는 곳이에요.", r.reasons().get(2));
        assertFalse(r.reasons().containsKey(99));
    }

    @Test
    void 모델이_JSON이_아닌_말을_하면_규칙_문장() {
        TasteAiExplainer ex = new TasteAiExplainer(ON, clientReturning("죄송해요 모르겠어요"), clock);
        TasteAiExplainer.Explanation r = ex.explain("r1", "ALL", group(), places());
        assertFalse(r.ai());
        assertNotNull(r.summary());
    }

    @Test
    void 성공한_결과는_10분_캐시된다() {
        ChatModel model = mock(ChatModel.class);
        when(model.getOptions()).thenReturn(ChatOptions.builder().build());
        when(model.call(any(Prompt.class))).thenReturn(new ChatResponse(List.of(new Generation(
                new AssistantMessage("{\"summary\":\"요약이에요.\",\"reasons\":[]}")))));
        TasteAiExplainer ex = new TasteAiExplainer(ON, ChatClient.create(model), clock);

        ex.explain("r1", "ALL", group(), places());
        ex.explain("r1", "ALL", group(), places());
        verify(model, times(1)).call(any(Prompt.class));

        now.set(now.get().plusSeconds(11 * 60));
        ex.explain("r1", "ALL", group(), places());
        verify(model, times(2)).call(any(Prompt.class));

        // 지역이 다르면 따로
        ex.explain("r1", "39-null", group(), places());
        verify(model, times(3)).call(any(Prompt.class));
    }

    @Test
    void 모델이_예외를_던지면_규칙_문장() {
        ChatModel model = mock(ChatModel.class);
        when(model.getOptions()).thenReturn(ChatOptions.builder().build());
        when(model.call(any(Prompt.class))).thenThrow(new RuntimeException("boom"));
        TasteAiExplainer ex = new TasteAiExplainer(ON, ChatClient.create(model), clock);
        assertFalse(ex.explain("r1", "ALL", group(), places()).ai());
    }

    @Test
    void 프롬프트에_멤버_이름이나_아이디는_들어가지_않는다() {
        String prompt = TasteAiExplainer.buildPrompt(group(), places());
        assertTrue(prompt.contains("성산일출봉"));
        assertFalse(prompt.contains("rt_a"));
    }

    @Test
    void 취향_테스트를_한_사람이_없으면_안내_문장() {
        assertTrue(TasteAiExplainer.templateSummary(GroupTaste.of(List.of())).contains("아직 취향 테스트"));
    }
}
