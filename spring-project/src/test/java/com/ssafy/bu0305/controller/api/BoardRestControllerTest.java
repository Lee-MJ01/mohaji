package com.ssafy.bu0305.controller.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.config.SessionConst;
import com.ssafy.bu0305.model.dto.Member;

/** 게시판 API 인증·인가·검증 (로컬 MySQL 필요, 테스트 후 롤백) */
@SpringBootTest(properties = "enjoytrip.news.auto-crawl=false")
@AutoConfigureMockMvc
@Transactional
class BoardRestControllerTest {

    @Autowired
    MockMvc mockMvc;

    private Member login(String id) {
        Member m = new Member();
        m.setUserId(id);
        m.setUserName(id);
        m.setRole("USER");
        return m;
    }

    @Test
    void 비로그인_글쓰기는_401() throws Exception {
        mockMvc.perform(post("/api/boards").contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"제목\",\"content\":\"내용\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void 빈_제목은_400과_메시지() throws Exception {
        mockMvc.perform(post("/api/boards").sessionAttr(SessionConst.LOGIN_MEMBER, login("ssafy"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"\",\"content\":\"내용\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("제목을 입력해 주세요."));
    }

    @Test
    void 정상_등록은_201과_id() throws Exception {
        mockMvc.perform(post("/api/boards").sessionAttr(SessionConst.LOGIN_MEMBER, login("ssafy"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"테스트 글\",\"content\":\"테스트 내용\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber());
    }

    @Test
    void 타인의_글을_PUT하면_403() throws Exception {
        // 샘플 데이터 1번 글 작성자는 traveler1
        mockMvc.perform(put("/api/boards/1").sessionAttr(SessionConst.LOGIN_MEMBER, login("seaview"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"가로채기\",\"content\":\"내용\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void 목록은_비로그인도_조회된다() throws Exception {
        mockMvc.perform(get("/api/boards?page=1&size=5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.totalPages").isNumber());
    }
}
