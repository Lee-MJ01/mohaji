package com.ssafy.bu0305.controller.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.config.SessionConst;
import com.ssafy.bu0305.model.dto.Member;

/** 취향 API : 질문은 누구나, 결과는 로그인 (로컬 MySQL 필요, 테스트 후 롤백) */
@SpringBootTest(properties = "enjoytrip.news.auto-crawl=false")
@AutoConfigureMockMvc
@Transactional
class TasteRestControllerTest {

    @Autowired
    MockMvc mockMvc;
    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        jdbc.update("INSERT INTO members (user_id, user_name, user_pw, email_id, email_domain) VALUES ('tc_a', 'tc_a', 'x', 'tc_a', 'test.com')");
    }

    private Member login() {
        Member m = new Member();
        m.setUserId("tc_a");
        m.setUserName("tc_a");
        m.setRole("USER");
        return m;
    }

    @Test
    void 질문은_로그인_없이() throws Exception {
        mockMvc.perform(get("/api/taste/questions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions.length()").value(12))
                .andExpect(jsonPath("$.questions[0].aRight").doesNotExist());
    }

    @Test
    void 결과는_로그인_필요() throws Exception {
        mockMvc.perform(get("/api/taste/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void 아직_안_했으면_204_저장하면_결과() throws Exception {
        mockMvc.perform(get("/api/taste/me").sessionAttr(SessionConst.LOGIN_MEMBER, login()))
                .andExpect(status().isNoContent());
        mockMvc.perform(put("/api/taste/me").sessionAttr(SessionConst.LOGIN_MEMBER, login())
                .contentType(MediaType.APPLICATION_JSON).content("{\"answers\":\"AAAAAAAAAAAA\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.typeName").isString())
                .andExpect(jsonPath("$.scores.pace").value(0));
        mockMvc.perform(put("/api/taste/me").sessionAttr(SessionConst.LOGIN_MEMBER, login())
                .contentType(MediaType.APPLICATION_JSON).content("{\"answers\":\"AB\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("모든 질문에 답해 주세요."));
    }
}
