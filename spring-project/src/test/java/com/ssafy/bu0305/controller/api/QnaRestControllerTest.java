package com.ssafy.bu0305.controller.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

/** QnA API 인증·인가·검증 (로컬 MySQL 필요, 테스트 후 롤백) */
@SpringBootTest(properties = "enjoytrip.news.auto-crawl=false")
@AutoConfigureMockMvc
@Transactional
class QnaRestControllerTest {

    @Autowired
    MockMvc mockMvc;

    private Member login(String id, String role) {
        Member m = new Member();
        m.setUserId(id);
        m.setUserName(id);
        m.setRole(role);
        return m;
    }

    @Test
    void 비로그인_질문_작성은_401() throws Exception {
        mockMvc.perform(post("/api/qna").contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"제목\",\"content\":\"내용\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void 빈_제목은_400과_메시지() throws Exception {
        mockMvc.perform(post("/api/qna").sessionAttr(SessionConst.LOGIN_MEMBER, login("ssafy", "USER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"\",\"content\":\"내용\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("제목을 입력해 주세요."));
    }

    @Test
    void 정상_등록은_201과_qnaId() throws Exception {
        mockMvc.perform(post("/api/qna").sessionAttr(SessionConst.LOGIN_MEMBER, login("ssafy", "USER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"테스트 질문\",\"content\":\"테스트 내용\",\"secret\":true}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.qnaId").isNumber());
    }

    @Test
    void 사용자_API에는_답변_엔드포인트가_없다_관리자_역할_세션이어도_마찬가지() throws Exception {
        mockMvc.perform(post("/api/qna/1/answers").sessionAttr(SessionConst.LOGIN_MEMBER, login("admin", "ADMIN"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"답변\"}"))
                .andExpect(status().is4xxClientError());
    }

    @Test
    void 목록은_비로그인도_조회된다() throws Exception {
        mockMvc.perform(get("/api/qna?page=1&size=5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.totalPages").isNumber());
    }

    @Test
    void 없는_질문은_404() throws Exception {
        mockMvc.perform(get("/api/qna/99999999"))
                .andExpect(status().isNotFound());
    }
}
