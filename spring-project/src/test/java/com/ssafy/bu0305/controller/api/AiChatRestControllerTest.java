package com.ssafy.bu0305.controller.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.ai.chat.AiChatMapper;
import com.ssafy.bu0305.ai.chat.AiConversation;
import com.ssafy.bu0305.ai.chat.AiMessage;
import com.ssafy.bu0305.ai.chat.DbDraftStore;
import com.ssafy.bu0305.ai.chat.SessionChatStore;
import com.ssafy.bu0305.ai.chat.SessionDraftStore;
import com.ssafy.bu0305.ai.itinerary.ItineraryDraft;
import com.ssafy.bu0305.config.SessionConst;
import com.ssafy.bu0305.model.dto.Member;

/** AI 대화 목록·조회·삭제·초안 API, 로그인 시 비회원 대화 이전 (로컬 MySQL 필요, 테스트 후 롤백) */
@SpringBootTest(properties = { "enjoytrip.news.auto-crawl=false", "enjoytrip.ai.api-key=" })
@AutoConfigureMockMvc
@Transactional
class AiChatRestControllerTest {

    @Autowired
    MockMvc mockMvc;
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
        for (String id : new String[] { "aicr_u1", "aicr_u2" }) {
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

    private String conversation(String userId) {
        String id = UUID.randomUUID().toString();
        mapper.insertConversation(new AiConversation(id, userId, "제목", null, null));
        return id;
    }

    @Test
    void 비로그인_목록은_401() throws Exception {
        mockMvc.perform(get("/api/ai/conversations")).andExpect(status().isUnauthorized());
    }

    @Test
    void 로그인_목록은_내_대화만() throws Exception {
        String mine = conversation("aicr_u1");
        conversation("aicr_u2");

        mockMvc.perform(get("/api/ai/conversations").sessionAttr(SessionConst.LOGIN_MEMBER, member("aicr_u1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].conversationId").value(mine));
    }

    @Test
    void 남의_대화와_없는_대화는_같은_403() throws Exception {
        String others = conversation("aicr_u2");
        for (String id : List.of(others, UUID.randomUUID().toString())) {
            mockMvc.perform(get("/api/ai/conversations/" + id).sessionAttr(SessionConst.LOGIN_MEMBER, member("aicr_u1")))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("볼 수 없는 대화예요."));
        }
    }

    @Test
    void 내_대화_조회와_삭제() throws Exception {
        String id = conversation("aicr_u1");
        mapper.insertMessage(new AiMessage(null, id, "USER", "안녕", null, null));
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(SessionConst.LOGIN_MEMBER, member("aicr_u1"));

        mockMvc.perform(get("/api/ai/conversations/" + id).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversation.conversationId").value(id))
                .andExpect(jsonPath("$.messages[0].content").value("안녕"))
                .andExpect(jsonPath("$.drafts.length()").value(0));
        mockMvc.perform(delete("/api/ai/conversations/" + id).session(session)).andExpect(status().isOk());
        mockMvc.perform(get("/api/ai/conversations/" + id).session(session)).andExpect(status().isForbidden());
    }

    @Test
    void 초안_조회는_본인_대화_것만_비로그인은_세션_것만() throws Exception {
        String conv = conversation("aicr_u1");
        ItineraryDraft draft = new ItineraryDraft(UUID.randomUUID().toString(), conv);
        dbDrafts.save(draft);

        mockMvc.perform(get("/api/ai/drafts/" + draft.draftId()).sessionAttr(SessionConst.LOGIN_MEMBER, member("aicr_u1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.draftId").value(draft.draftId()));
        mockMvc.perform(get("/api/ai/drafts/" + draft.draftId()).sessionAttr(SessionConst.LOGIN_MEMBER, member("aicr_u2")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/ai/drafts/" + draft.draftId())).andExpect(status().isForbidden());

        MockHttpSession guest = new MockHttpSession();
        ItineraryDraft guestDraft = new ItineraryDraft(UUID.randomUUID().toString(), sessionChat.conversationId(guest));
        new SessionDraftStore(guest).save(guestDraft);
        mockMvc.perform(get("/api/ai/drafts/" + guestDraft.draftId()).session(guest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.draftId").value(guestDraft.draftId()));
    }

    @Test
    void 로그인하면_세션_대화가_계정으로_옮겨진다() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String conversationId = sessionChat.conversationId(session);
        sessionChat.forSession(session).saveAll(conversationId,
                List.of(new UserMessage("제주도 가고 싶어요"), new AssistantMessage("좋아요.")));

        mockMvc.perform(post("/api/auth/login").session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":\"traveler1\",\"userPw\":\"traveler1234\"}"))
                .andExpect(status().isOk());

        assertEquals(2, mapper.allMessages(conversationId).size());
        assertEquals("traveler1", mapper.findConversation(conversationId).userId());
        assertNull(session.getAttribute(SessionChatStore.ATTR));
    }

    private ItineraryDraft saveDraftFor(String conv, List<Integer> attractionNos) {
        java.time.LocalDate d = java.time.LocalDate.of(2026, 5, 1);
        List<ItineraryDraft.Item> items = new java.util.ArrayList<>();
        for (int i = 0; i < attractionNos.size(); i++) {
            items.add(new ItineraryDraft.Item(i + 1, attractionNos.get(i), "장소", "관광지", "09:00", 60, "좋아요", null));
        }
        ItineraryDraft draft = new ItineraryDraft(UUID.randomUUID().toString(), conv, "나의 여행", null, d, d, 2,
                List.of("봄 기준"), "AI", List.of(new ItineraryDraft.Day(1, d, null, items)), List.of(), List.of(), null, false);
        dbDrafts.save(draft);
        return draft;
    }

    @Test
    void 초안_계획_저장_비로그인은_401() throws Exception {
        mockMvc.perform(post("/api/ai/drafts/" + UUID.randomUUID() + "/plan")).andExpect(status().isUnauthorized());
    }

    @Test
    void 초안_계획_저장_성공은_201과_계획_장소_블록이_생긴다() throws Exception {
        List<Integer> nos = jdbc.queryForList("SELECT no FROM attractions LIMIT 2", Integer.class);
        ItineraryDraft draft = saveDraftFor(conversation("aicr_u1"), nos);

        String body = mockMvc.perform(post("/api/ai/drafts/" + draft.draftId() + "/plan")
                .sessionAttr(SessionConst.LOGIN_MEMBER, member("aicr_u1")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.message").value("여행 계획으로 저장했어요."))
                .andReturn().getResponse().getContentAsString();
        int planId = new com.fasterxml.jackson.databind.ObjectMapper().readTree(body).get("planId").asInt();

        assertEquals("나의 여행",
                jdbc.queryForObject("SELECT title FROM plans WHERE plan_id = ? AND user_id = 'aicr_u1'", String.class, planId));
        assertEquals(nos.size(),
                jdbc.queryForObject("SELECT COUNT(*) FROM plan_items WHERE plan_id = ?", Integer.class, planId));
        assertEquals(true, jdbc.queryForObject("SELECT COUNT(*) FROM plan_regions WHERE plan_id = ?", Integer.class,
                planId) >= 1);
    }

    @Test
    void 초안_계획_저장_남의_초안은_403() throws Exception {
        List<Integer> nos = jdbc.queryForList("SELECT no FROM attractions LIMIT 1", Integer.class);
        ItineraryDraft draft = saveDraftFor(conversation("aicr_u2"), nos);

        mockMvc.perform(post("/api/ai/drafts/" + draft.draftId() + "/plan")
                .sessionAttr(SessionConst.LOGIN_MEMBER, member("aicr_u1")))
                .andExpect(status().isForbidden());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM plans WHERE user_id = 'aicr_u1'", Integer.class));
    }

    @Test
    void 날짜_미정_초안_저장은_본문의_날짜를_시작일로_쓴다() throws Exception {
        String conv = conversation("aicr_u1");
        int no = jdbc.queryForObject("SELECT no FROM attractions LIMIT 1", Integer.class);
        ItineraryDraft draft = new ItineraryDraft(UUID.randomUUID().toString(), conv, "부산 2박 3일", null,
                null, null, 2, List.of(), "AI", List.of(
                        new ItineraryDraft.Day(1, null, null, List.of(
                                new ItineraryDraft.Item(1, no, "장소", "관광지", "10:00", 60, null, null))),
                        new ItineraryDraft.Day(2, null, null, List.of()),
                        new ItineraryDraft.Day(3, null, null, List.of())),
                List.of(), List.of(), null, true);
        dbDrafts.save(draft);
        var start = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Seoul")).plusDays(2);
        String body = mockMvc.perform(post("/api/ai/drafts/" + draft.draftId() + "/plan")
                .sessionAttr(SessionConst.LOGIN_MEMBER, member("aicr_u1"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"startDate\":\"" + start + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        int planId = new com.fasterxml.jackson.databind.ObjectMapper().readTree(body).get("planId").asInt();

        assertEquals(start, jdbc.queryForObject("SELECT start_date FROM plans WHERE plan_id = ?",
                java.time.LocalDate.class, planId));
        assertEquals(start.plusDays(2), jdbc.queryForObject("SELECT end_date FROM plans WHERE plan_id = ?",
                java.time.LocalDate.class, planId));
    }

    @Test
    void 날짜_형식이_잘못된_저장_요청은_400() throws Exception {
        mockMvc.perform(post("/api/ai/drafts/" + UUID.randomUUID() + "/plan")
                .sessionAttr(SessionConst.LOGIN_MEMBER, member("aicr_u1"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"startDate\":\"2027-02-30\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("날짜 형식이 맞지 않아요."));
    }
}
