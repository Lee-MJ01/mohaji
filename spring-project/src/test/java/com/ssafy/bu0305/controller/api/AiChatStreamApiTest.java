package com.ssafy.bu0305.controller.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.ai.agent.AgentReply;
import com.ssafy.bu0305.ai.agent.TravelAgent;
import com.ssafy.bu0305.ai.chat.AiChatMapper;
import com.ssafy.bu0305.ai.chat.AiConversation;
import com.ssafy.bu0305.ai.itinerary.StepListener;
import com.ssafy.bu0305.config.SessionConst;
import com.ssafy.bu0305.model.dto.Member;

/** 대화 SSE 스트림 API : 에이전트는 목, 키는 일부러 켠다 (로컬 MySQL 필요, 테스트 후 롤백) */
@SpringBootTest(properties = { "enjoytrip.news.auto-crawl=false", "enjoytrip.ai.api-key=test-key",
        "enjoytrip.ai.rate-limit-per-minute=3" })
@AutoConfigureMockMvc
@Transactional
class AiChatStreamApiTest {

    @Autowired
    MockMvc mockMvc;
    @Autowired
    AiChatMapper mapper;
    @Autowired
    JdbcTemplate jdbc;
    @MockitoBean
    TravelAgent agent;

    @BeforeEach
    void members() {
        for (String id : new String[] { "aist_u1", "aist_u2" }) {
            jdbc.update("INSERT INTO members (user_id, user_name, user_pw, email_id, email_domain) "
                    + "VALUES (?, '스트림', 'x', ?, 'test.com')", id, id);
        }
    }

    private static Member member(String id) {
        Member m = new Member();
        m.setUserId(id);
        m.setUserName(id);
        m.setRole("USER");
        return m;
    }

    private static String body(String conversationId, String message) {
        String c = conversationId == null ? "" : "\"conversationId\":\"" + conversationId + "\",";
        return "{" + c + "\"message\":\"" + message + "\"}";
    }

    @Test
    void 비로그인_스트림은_done_이벤트로_끝난다() throws Exception {
        when(agent.reply(any(), any(), any(), any(), any(), any())).thenAnswer(inv -> {
            StepListener steps = inv.getArgument(5);
            steps.step("핫플을 찾는 중이에요");
            return new AgentReply("안녕하세요, 여행 도우미예요", null);
        });
        MockHttpSession session = new MockHttpSession();

        MvcResult started = mockMvc.perform(post("/api/ai/chat/stream").session(session)
                .contentType(MediaType.APPLICATION_JSON).accept(MediaType.TEXT_EVENT_STREAM)
                .content(body(null, "안녕")))
                .andExpect(request().asyncStarted()).andReturn();

        for (int i = 0; i < 50 && !started.getResponse().getContentAsString().contains("event:done"); i++) {
            Thread.sleep(100);
        }
        mockMvc.perform(asyncDispatch(started)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("event:done")));
        String text = started.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(text).contains("event:conversation").contains("event:step").contains("핫플을 찾는 중이에요")
                .contains("event:answer").contains("안녕하세요, 여행 도우미예요").contains("event:done");
    }

    @Test
    void 남의_대화_id는_스트림_전에_403_JSON() throws Exception {
        String other = UUID.randomUUID().toString();
        mapper.insertConversation(new AiConversation(other, "aist_u2", "제목", null, null));

        mockMvc.perform(post("/api/ai/chat/stream").sessionAttr(SessionConst.LOGIN_MEMBER, member("aist_u1"))
                .contentType(MediaType.APPLICATION_JSON).accept(MediaType.TEXT_EVENT_STREAM)
                .content(body(other, "안녕")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("볼 수 없는 대화예요."));
    }

    @Test
    void 분당_제한을_넘으면_429_JSON() throws Exception {
        when(agent.reply(any(), any(), any(), any(), any(), any())).thenReturn(new AgentReply("답", null));
        MockHttpSession session = new MockHttpSession();
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/api/ai/chat/stream").session(session).contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.TEXT_EVENT_STREAM).content(body(null, "안녕 " + i)))
                    .andExpect(request().asyncStarted());
        }
        mockMvc.perform(post("/api/ai/chat/stream").session(session).contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.TEXT_EVENT_STREAM).content(body(null, "또")))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.message").value("잠시 후 다시 시도해 주세요."));
    }

    @Test
    void 빈_메시지는_400() throws Exception {
        mockMvc.perform(post("/api/ai/chat/stream").contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.TEXT_EVENT_STREAM).content(body(null, "")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("질문을 입력해 주세요."));
    }
}
