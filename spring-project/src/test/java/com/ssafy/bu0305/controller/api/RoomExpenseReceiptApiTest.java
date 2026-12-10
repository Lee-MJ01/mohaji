package com.ssafy.bu0305.controller.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;
import com.ssafy.bu0305.config.SessionConst;
import com.ssafy.bu0305.model.dto.Member;

/** 영수증 올리기 API 인증·권한·검증 (로컬 MySQL 필요, 테스트 후 롤백) */
@SpringBootTest(properties = "enjoytrip.news.auto-crawl=false")
@AutoConfigureMockMvc
@Transactional
class RoomExpenseReceiptApiTest {

    @Autowired
    MockMvc mockMvc;
    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        for (String id : new String[] { "rr_owner", "rr_out" }) {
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

    private String createRoom() throws Exception {
        MvcResult r = mockMvc.perform(post("/api/rooms").sessionAttr(SessionConst.LOGIN_MEMBER, login("rr_owner"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"영수증 방\"}"))
                .andExpect(status().isCreated()).andReturn();
        return JsonPath.read(r.getResponse().getContentAsString(), "$.room.roomId");
    }

    @Test
    void 비로그인은_401() throws Exception {
        MockMultipartFile img = new MockMultipartFile("image", "a.png", "image/png", new byte[] { 1 });
        mockMvc.perform(multipart("/api/rooms/abc/expenses/receipt-scan").file(img))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void 방_멤버가_아니면_403() throws Exception {
        String roomId = createRoom();
        MockMultipartFile img = new MockMultipartFile("image", "a.png", "image/png", new byte[] { 1 });
        mockMvc.perform(multipart("/api/rooms/" + roomId + "/expenses/receipt-scan").file(img)
                .sessionAttr(SessionConst.LOGIN_MEMBER, login("rr_out")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("들어갈 수 없는 방이에요."));
    }

    @Test
    void 이미지가_아니면_400() throws Exception {
        String roomId = createRoom();
        MockMultipartFile txt = new MockMultipartFile("image", "a.txt", "text/plain", "hello".getBytes());
        mockMvc.perform(multipart("/api/rooms/" + roomId + "/expenses/receipt-scan").file(txt)
                .sessionAttr(SessionConst.LOGIN_MEMBER, login("rr_owner")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("이미지 파일만 올릴 수 있어요."));
    }
}
