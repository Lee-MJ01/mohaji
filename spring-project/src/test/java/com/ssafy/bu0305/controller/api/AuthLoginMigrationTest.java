package com.ssafy.bu0305.controller.api;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.ssafy.bu0305.ai.chat.ConversationService;
import com.ssafy.bu0305.config.SessionConst;

/** 비회원 대화 이전이 실패해도 로그인은 성공해야 한다 */
@SpringBootTest(properties = { "enjoytrip.news.auto-crawl=false", "enjoytrip.ai.api-key=" })
@AutoConfigureMockMvc
class AuthLoginMigrationTest {

    @Autowired
    MockMvc mockMvc;
    @MockitoBean
    ConversationService conversationService;

    @Test
    void migrateGuestThrows_loginStillSucceeds() throws Exception {
        doThrow(new RuntimeException("테이블 없음")).when(conversationService).migrateGuest(any(), anyString());
        MockHttpSession session = new MockHttpSession();

        mockMvc.perform(post("/api/auth/login").session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":\"traveler1\",\"userPw\":\"traveler1234\"}"))
                .andExpect(status().isOk());

        assertNotNull(session.getAttribute(SessionConst.LOGIN_MEMBER));
    }
}
