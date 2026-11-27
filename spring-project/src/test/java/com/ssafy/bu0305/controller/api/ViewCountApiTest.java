package com.ssafy.bu0305.controller.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.config.SessionConst;
import com.ssafy.bu0305.model.dto.Member;

/** 조회수 API (로컬 MySQL 필요, 테스트 후 롤백) */
@SpringBootTest(properties = "enjoytrip.news.auto-crawl=false")
@AutoConfigureMockMvc
@Transactional
class ViewCountApiTest {

    private static final String UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/140.0 Safari/537.36";

    @Autowired
    MockMvc mockMvc;
    @Autowired
    JdbcTemplate jdbc;

    private int count(String sql) {
        return jdbc.queryForObject(sql, Integer.class);
    }

    @Test
    void 같은_세션에서_게시글을_두_번_열면_1만_오르고_응답에도_반영된다() throws Exception {
        int before = count("SELECT hit FROM boards WHERE board_id = 1");
        MockHttpSession session = new MockHttpSession();

        mockMvc.perform(get("/api/boards/1").session(session).header("User-Agent", UA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hit").value(before + 1));
        mockMvc.perform(get("/api/boards/1").session(session).header("User-Agent", UA))
                .andExpect(jsonPath("$.hit").value(before + 1));

        assertEquals(before + 1, count("SELECT hit FROM boards WHERE board_id = 1"));
    }

    @Test
    void 봇이_열면_세지_않는다() throws Exception {
        int before = count("SELECT hit FROM hotplaces WHERE hotplace_id = 2");

        mockMvc.perform(get("/api/hotplaces/2").header("User-Agent", "Googlebot/2.1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hit").value(before));
    }

    @Test
    void 비밀_질문을_남이_열어_403이면_세지_않는다() throws Exception {
        int before = count("SELECT hit FROM qna_questions WHERE qna_id = 3");
        Member other = new Member();
        other.setUserId("seaview");
        other.setRole("USER");

        mockMvc.perform(get("/api/qna/3").sessionAttr(SessionConst.LOGIN_MEMBER, other).header("User-Agent", UA))
                .andExpect(status().isForbidden());

        assertEquals(before, count("SELECT hit FROM qna_questions WHERE qna_id = 3"));
    }

    @Test
    void 비공개_계획을_비로그인이_열어_403이면_세지_않는다() throws Exception {
        int before = count("SELECT hit FROM plans WHERE plan_id = 2");

        mockMvc.perform(get("/api/plans/2").header("User-Agent", UA)).andExpect(status().isForbidden());

        assertEquals(before, count("SELECT hit FROM plans WHERE plan_id = 2"));
    }

    @Test
    void 열어_본_뒤_참여를_알리면_참여_조회수가_오른다() throws Exception {
        int before = count("SELECT engaged_hit FROM plans WHERE plan_id = 1");
        MockHttpSession session = new MockHttpSession();

        mockMvc.perform(get("/api/plans/1").session(session).header("User-Agent", UA)).andExpect(status().isOk());
        mockMvc.perform(post("/api/views/plans/1/engaged").session(session).header("User-Agent", UA))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/views/plans/1/engaged").session(session).header("User-Agent", UA))
                .andExpect(status().isNoContent());

        assertEquals(before + 1, count("SELECT engaged_hit FROM plans WHERE plan_id = 1"));
    }

    @Test
    void 모르는_대상은_404() throws Exception {
        mockMvc.perform(post("/api/views/members/1/engaged").header("User-Agent", UA)).andExpect(status().isNotFound());
    }

    @Test
    void 많이_본_순_정렬을_받는다() throws Exception {
        mockMvc.perform(get("/api/boards?sort=views&size=3")).andExpect(status().isOk());
        mockMvc.perform(get("/api/qna?sort=views&size=3")).andExpect(status().isOk());
        mockMvc.perform(get("/api/hotplaces?sort=views&size=3")).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].hit").isNumber());
        mockMvc.perform(get("/api/plans/public?sort=views&size=3")).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].hit").isNumber());
    }
}
