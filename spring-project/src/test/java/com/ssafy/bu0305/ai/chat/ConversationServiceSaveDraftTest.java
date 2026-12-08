package com.ssafy.bu0305.ai.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpSession;

import com.ssafy.bu0305.ai.itinerary.ItineraryDraft;
import com.ssafy.bu0305.ai.itinerary.ItineraryDraft.Day;
import com.ssafy.bu0305.ai.itinerary.ItineraryDraft.Item;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.PlanRequest;
import com.ssafy.bu0305.model.service.PlanService;

/** 초안 → 계획 저장 서비스 단위 테스트 (DB 없이) */
class ConversationServiceSaveDraftTest {

    AiChatMapper mapper = mock(AiChatMapper.class);
    DbDraftStore dbDrafts = mock(DbDraftStore.class);
    PlanService planService = mock(PlanService.class);
    ConversationServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ConversationServiceImpl(mapper, dbDrafts, mock(SessionChatStore.class), planService);
    }

    private static Member member(String id) {
        Member m = new Member();
        m.setUserId(id);
        return m;
    }

    private static ItineraryDraft draft() {
        LocalDate d = LocalDate.of(2026, 5, 1);
        return new ItineraryDraft("d1", "c1", "나의 여행", null, d, d, 0, List.of(), "AI",
                List.of(new Day(1, d, null, List.of(new Item(1, 10, "장소", "관광지", "09:00", 60, "좋아요", null)))),
                List.of(), List.of(), null, false);
    }

    @Test
    void 남의_초안은_403이고_계획을_만들지_않는다() {
        when(mapper.findDraft("d1")).thenReturn(Map.of("conversationId", "c1"));
        when(mapper.findConversation("c1")).thenReturn(new AiConversation("c1", "other", "t", null, null));

        ApiException e = assertThrows(ApiException.class,
                () -> service.saveDraftAsPlan(member("me"), new MockHttpSession(), "d1", null));

        assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
        verify(planService, never()).create(any(), any());
    }

    @Test
    void 없는_초안은_403() {
        ApiException e = assertThrows(ApiException.class,
                () -> service.saveDraftAsPlan(member("me"), new MockHttpSession(), "nope", null));
        assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
    }

    @Test
    void 성공하면_변환_결과와_로그인_회원으로_create를_부른다() {
        Member me = member("me");
        when(mapper.findDraft("d1")).thenReturn(Map.of("conversationId", "c1"));
        when(mapper.findConversation("c1")).thenReturn(new AiConversation("c1", "me", "t", null, null));
        when(dbDrafts.find("d1")).thenReturn(Optional.of(draft()));
        when(planService.create(any(), any())).thenReturn(77);

        int planId = service.saveDraftAsPlan(me, new MockHttpSession(), "d1", null);

        assertEquals(77, planId);
        ArgumentCaptor<PlanRequest> cap = ArgumentCaptor.forClass(PlanRequest.class);
        verify(planService).create(eq(me), cap.capture());
        assertEquals("나의 여행", cap.getValue().getTitle());
        assertEquals(1, cap.getValue().getItems().size());
        assertEquals(10, cap.getValue().getItems().get(0).getAttractionNo());
    }
}
