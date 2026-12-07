package com.ssafy.bu0305.controller.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

/** 친구 API : 로그인 필요, 요청 → 수락 → 목록 → 끊기 (로컬 MySQL 필요, 테스트 후 롤백) */
@SpringBootTest(properties = "enjoytrip.news.auto-crawl=false")
@AutoConfigureMockMvc
@Transactional
class FriendRestControllerTest {

    @Autowired
    MockMvc mockMvc;
    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        for (String id : new String[] { "fc_a", "fc_b" }) {
            jdbc.update("INSERT INTO members (user_id, user_name, user_pw, email_id, email_domain) VALUES (?, ?, 'x', ?, 'test.com')",
                    id, id, id);
        }
    }

    private Member login(String id) {
        Member m = new Member();
        m.setUserId(id);
        m.setUserName(id);
        m.setRole("USER");
        return m;
    }

    @Test
    void 비로그인은_401() throws Exception {
        mockMvc.perform(get("/api/friends")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/friends/requests").contentType(MediaType.APPLICATION_JSON).content("{\"userId\":\"fc_b\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void 요청_수락_목록_끊기() throws Exception {
        mockMvc.perform(post("/api/friends/requests").sessionAttr(SessionConst.LOGIN_MEMBER, login("fc_a"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"userId\":\"fc_b\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));

        mockMvc.perform(get("/api/friends").sessionAttr(SessionConst.LOGIN_MEMBER, login("fc_b")))
                .andExpect(jsonPath("$.received[0].userId").value("fc_a"));

        mockMvc.perform(post("/api/friends/requests/fc_a/accept").sessionAttr(SessionConst.LOGIN_MEMBER, login("fc_b")))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/friends").sessionAttr(SessionConst.LOGIN_MEMBER, login("fc_a")))
                .andExpect(jsonPath("$.friends[0].userId").value("fc_b"))
                .andExpect(jsonPath("$.friends[0].userName").value("fc_b"))
                .andExpect(jsonPath("$.received.length()").value(0));

        mockMvc.perform(delete("/api/friends/fc_b").sessionAttr(SessionConst.LOGIN_MEMBER, login("fc_a")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/friends").sessionAttr(SessionConst.LOGIN_MEMBER, login("fc_a")))
                .andExpect(jsonPath("$.friends.length()").value(0));
    }

    @Test
    void 없는_아이디는_404_메시지() throws Exception {
        mockMvc.perform(post("/api/friends/requests").sessionAttr(SessionConst.LOGIN_MEMBER, login("fc_a"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"userId\":\"fc_nobody\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("없는 아이디예요."));
    }
}
