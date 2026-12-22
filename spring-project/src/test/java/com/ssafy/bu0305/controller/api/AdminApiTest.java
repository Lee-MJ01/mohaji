package com.ssafy.bu0305.controller.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.config.SessionConst;
import com.ssafy.bu0305.model.dto.Member;

/** 관리자 분리 : 인증(세션 키 분리)·관리자 API·관리 기록 (로컬 MySQL 필요, 테스트 후 롤백) */
@SpringBootTest(properties = "enjoytrip.news.auto-crawl=false")
@AutoConfigureMockMvc
@Transactional
class AdminApiTest {

    private static final String LOGIN_FAIL = "아이디 또는 비밀번호가 맞지 않아요.";

    @Autowired
    MockMvc mockMvc;
    @Autowired
    JdbcTemplate jdbc;

    private Member member(String id, String role) {
        Member m = new Member();
        m.setUserId(id);
        m.setUserName(id);
        m.setRole(role);
        return m;
    }

    private String loginJson(String id, String pw) {
        return "{\"userId\":\"" + id + "\",\"userPw\":\"" + pw + "\"}";
    }

    /** 시드 관리자(admin)로 관리자 로그인한 세션 */
    private MockHttpSession adminSession() throws Exception {
        MockHttpSession session = new MockHttpSession();
        mockMvc.perform(post("/api/admin/auth/login").session(session).contentType(MediaType.APPLICATION_JSON)
                .content(loginJson("admin", "admin1234")))
                .andExpect(status().isOk());
        return session;
    }

    private int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    // ---------- 세션 분리·접근 제어 ----------

    @Test
    void 비로그인은_관리자_API가_401과_메시지() throws Exception {
        mockMvc.perform(get("/api/admin/stats"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("관리자 로그인이 필요해요."));
    }

    @Test
    void 사용자_세션은_ADMIN_역할이어도_관리자_API가_401() throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(SessionConst.LOGIN_MEMBER, member("admin", "ADMIN"));

        mockMvc.perform(get("/api/admin/stats").session(session)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/accounts").session(session)).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/admin/boards/1").session(session)).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/admin/news/crawl").session(session)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/auth/me").session(session)).andExpect(status().isUnauthorized());
    }

    @Test
    void 관리자_로그인하면_관리자_API를_쓸_수_있고_사용자_키는_채우지_않는다() throws Exception {
        MockHttpSession session = adminSession();

        assertNotNull(session.getAttribute(SessionConst.LOGIN_ADMIN));
        assertNull(session.getAttribute(SessionConst.LOGIN_MEMBER));
        mockMvc.perform(get("/api/admin/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value("admin"))
                .andExpect(jsonPath("$.userPw").doesNotExist());
        mockMvc.perform(get("/api/admin/stats").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.boards").isNumber());
        // 관리자 세션은 사용자 API 의 로그인으로 인정되지 않는다
        mockMvc.perform(get("/api/auth/me").session(session)).andExpect(status().isUnauthorized());
    }

    @Test
    void 일반_회원은_관리자_로그인이_401_같은_메시지() throws Exception {
        MockHttpSession session = new MockHttpSession();

        mockMvc.perform(post("/api/admin/auth/login").session(session).contentType(MediaType.APPLICATION_JSON)
                .content(loginJson("traveler1", "traveler1234")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value(LOGIN_FAIL));
        assertNull(session.getAttribute(SessionConst.LOGIN_ADMIN));
    }

    @Test
    void 틀린_비밀번호와_없는_아이디도_같은_401_메시지() throws Exception {
        mockMvc.perform(post("/api/admin/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(loginJson("admin", "wrong-password")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value(LOGIN_FAIL));
        mockMvc.perform(post("/api/admin/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(loginJson("nobody-here", "whatever123")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value(LOGIN_FAIL));
    }

    @Test
    void 관리자_계정은_사용자_로그인이_401_같은_메시지() throws Exception {
        MockHttpSession session = new MockHttpSession();

        mockMvc.perform(post("/api/auth/login").session(session).contentType(MediaType.APPLICATION_JSON)
                .content(loginJson("admin", "admin1234")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value(LOGIN_FAIL));
        assertNull(session.getAttribute(SessionConst.LOGIN_MEMBER));
    }

    @Test
    void 일반_회원은_사용자_로그인이_된다() throws Exception {
        MockHttpSession session = new MockHttpSession();

        mockMvc.perform(post("/api/auth/login").session(session).contentType(MediaType.APPLICATION_JSON)
                .content(loginJson("traveler1", "traveler1234")))
                .andExpect(status().isOk());
        assertNotNull(session.getAttribute(SessionConst.LOGIN_MEMBER));
    }

    @Test
    void 사용자_로그아웃은_관리자_로그인을_유지하고_그_반대도_같다() throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(SessionConst.LOGIN_MEMBER, member("traveler1", "USER"));
        session.setAttribute(SessionConst.LOGIN_ADMIN, member("admin", "ADMIN"));

        mockMvc.perform(post("/api/auth/logout").session(session)).andExpect(status().isOk());
        assertNull(session.getAttribute(SessionConst.LOGIN_MEMBER));
        assertNotNull(session.getAttribute(SessionConst.LOGIN_ADMIN));
        assertEquals(false, session.isInvalid());

        session.setAttribute(SessionConst.LOGIN_MEMBER, member("traveler1", "USER"));
        mockMvc.perform(post("/api/admin/auth/logout").session(session)).andExpect(status().isOk());
        assertNull(session.getAttribute(SessionConst.LOGIN_ADMIN));
        assertNotNull(session.getAttribute(SessionConst.LOGIN_MEMBER));
        assertEquals(false, session.isInvalid());
    }

    // ---------- 계정 관리 ----------

    @Test
    void 관리자가_계정을_추가하면_새_계정으로_관리자_로그인이_되고_사용자_로그인은_안_된다() throws Exception {
        MockHttpSession session = adminSession();

        mockMvc.perform(post("/api/admin/accounts").session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":\"newadmin1\",\"userName\":\"새관리자\",\"email\":\"newadmin1@ssafy.com\","
                        + "\"tempPassword\":\"temp-pass-1\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").value("newadmin1"));

        assertEquals("ADMIN", jdbc.queryForObject("SELECT role FROM members WHERE user_id = 'newadmin1'", String.class));
        mockMvc.perform(post("/api/admin/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(loginJson("newadmin1", "temp-pass-1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value("newadmin1"));
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(loginJson("newadmin1", "temp-pass-1")))
                .andExpect(status().isUnauthorized());

        // 목록에는 만든 사람이 나온다 (SQL 로 넣은 초기 계정 admin 은 null)
        mockMvc.perform(get("/api/admin/accounts").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.userId=='newadmin1')].createdBy").value("admin"))
                .andExpect(jsonPath("$[?(@.userId=='newadmin1')].email").value("newadmin1@ssafy.com"))
                .andExpect(jsonPath("$[?(@.userId=='newadmin1')].userPw").isEmpty());
    }

    @Test
    void 계정_추가는_회원가입과_같은_검증과_중복_검사() throws Exception {
        MockHttpSession session = adminSession();

        // 아이디 형식 (대문자 불가)
        mockMvc.perform(post("/api/admin/accounts").session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":\"BadId\",\"userName\":\"이름\",\"email\":\"a@ssafy.com\",\"tempPassword\":\"temp-pass-1\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("아이디는 영문 소문자와 숫자로 4~20자여야 해요."));
        // 비밀번호 길이
        mockMvc.perform(post("/api/admin/accounts").session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":\"shortpw1\",\"userName\":\"이름\",\"email\":\"a@ssafy.com\",\"tempPassword\":\"short\"}"))
                .andExpect(status().isBadRequest());
        // 이메일 형식
        mockMvc.perform(post("/api/admin/accounts").session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":\"noemail1\",\"userName\":\"이름\",\"email\":\"not-an-email\",\"tempPassword\":\"temp-pass-1\"}"))
                .andExpect(status().isBadRequest());
        // 아이디 중복 (일반 회원 아이디와도 겹치지 않아야 한다)
        mockMvc.perform(post("/api/admin/accounts").session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":\"traveler1\",\"userName\":\"이름\",\"email\":\"zz@ssafy.com\",\"tempPassword\":\"temp-pass-1\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("이미 사용 중인 아이디예요."));
    }

    @Test
    void 일반_가입_요청에_role_ADMIN을_넣어도_USER로_만들어진다() throws Exception {
        mockMvc.perform(post("/api/members").contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":\"sneaky01\",\"userName\":\"이름\",\"userPw\":\"password1\","
                        + "\"agreedTerms\":true,\"emailId\":\"sneaky01\",\"emailDomain\":\"ssafy.com\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isCreated());

        assertEquals("USER", jdbc.queryForObject("SELECT role FROM members WHERE user_id = 'sneaky01'", String.class));
    }

    @Test
    void 내_비밀번호를_바꾸면_새_비밀번호로만_로그인되고_기록이_남는다() throws Exception {
        MockHttpSession session = adminSession();
        mockMvc.perform(post("/api/admin/accounts").session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":\"pwadmin1\",\"userName\":\"이름\",\"email\":\"pwadmin1@ssafy.com\","
                        + "\"tempPassword\":\"temp-pass-1\"}"))
                .andExpect(status().isCreated());
        MockHttpSession mine = new MockHttpSession();
        mockMvc.perform(post("/api/admin/auth/login").session(mine).contentType(MediaType.APPLICATION_JSON)
                .content(loginJson("pwadmin1", "temp-pass-1")))
                .andExpect(status().isOk());

        // 현재 비밀번호가 틀리면 400
        mockMvc.perform(put("/api/admin/auth/password").session(mine).contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"wrong-pass\",\"newPassword\":\"brand-new-pass\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("현재 비밀번호가 맞지 않아요."));
        // 새 비밀번호가 짧으면 400
        mockMvc.perform(put("/api/admin/auth/password").session(mine).contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"temp-pass-1\",\"newPassword\":\"short\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/admin/auth/password").session(mine).contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"temp-pass-1\",\"newPassword\":\"brand-new-pass\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/admin/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(loginJson("pwadmin1", "temp-pass-1")))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/admin/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(loginJson("pwadmin1", "brand-new-pass")))
                .andExpect(status().isOk());
        assertEquals(1, count("SELECT COUNT(*) FROM admin_logs WHERE admin_id = 'pwadmin1' AND action = 'PASSWORD_CHANGE'"));
    }

    // ---------- 관리 기록 ----------

    @Test
    void 관리자_쓰기_작업은_관리_기록에_남고_logs로_조회된다() throws Exception {
        MockHttpSession session = adminSession();
        int before = count("SELECT COUNT(*) FROM admin_logs WHERE admin_id = 'admin'");

        mockMvc.perform(post("/api/admin/notices").session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"기록 테스트 공지\",\"content\":\"내용\",\"pinned\":false}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber());

        assertEquals(before + 1, count("SELECT COUNT(*) FROM admin_logs WHERE admin_id = 'admin'"));
        assertEquals("admin", jdbc.queryForObject(
                "SELECT user_id FROM notices WHERE title = '기록 테스트 공지'", String.class));
        mockMvc.perform(get("/api/admin/logs?limit=5").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].action").value("NOTICE_CREATE"))
                .andExpect(jsonPath("$[0].adminId").value("admin"))
                .andExpect(jsonPath("$[0].targetType").value("NOTICE"))
                .andExpect(jsonPath("$[0].summary").value("공지 등록: 기록 테스트 공지"));
    }

    @Test
    void 콘텐츠_삭제는_관리자_API로_하고_기록이_남는다() throws Exception {
        MockHttpSession session = adminSession();
        int boards = count("SELECT COUNT(*) FROM boards");
        int comments = count("SELECT COUNT(*) FROM comments");
        int boardWithComments = count("SELECT board_id FROM comments LIMIT 1");
        int commentId = count("SELECT comment_id FROM comments WHERE board_id = ? LIMIT 1", boardWithComments);

        mockMvc.perform(delete("/api/admin/comments/" + commentId).session(session)).andExpect(status().isOk());
        mockMvc.perform(delete("/api/admin/boards/" + boardWithComments).session(session)).andExpect(status().isOk());
        mockMvc.perform(delete("/api/admin/boards/" + boardWithComments).session(session)).andExpect(status().isNotFound());

        assertEquals(boards - 1, count("SELECT COUNT(*) FROM boards"));
        assertEquals(true, count("SELECT COUNT(*) FROM comments") < comments);
        assertEquals(1, count("SELECT COUNT(*) FROM admin_logs WHERE action = 'COMMENT_DELETE' AND target_id = ?", commentId));
        assertEquals(1, count("SELECT COUNT(*) FROM admin_logs WHERE action = 'BOARD_DELETE' AND target_id = ?", boardWithComments));
    }

    @Test
    void 사용자_API로는_관리자_역할_세션도_남의_글을_못_지운다() throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(SessionConst.LOGIN_MEMBER, member("admin", "ADMIN"));

        mockMvc.perform(delete("/api/boards/1").session(session)).andExpect(status().isForbidden());
    }

    @Test
    void 사용자_API의_공지_쓰기_엔드포인트는_사라졌다() throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(SessionConst.LOGIN_MEMBER, member("admin", "ADMIN"));

        mockMvc.perform(post("/api/notices").session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"t\",\"content\":\"c\"}"))
                .andExpect(status().is4xxClientError());
        mockMvc.perform(delete("/api/notices/1").session(session)).andExpect(status().is4xxClientError());
    }

    // ---------- QnA 답변·콘텐츠 목록 ----------

    @Test
    void 관리자_QnA_목록은_비밀글도_보이고_답변을_달면_기록이_남는다() throws Exception {
        MockHttpSession session = adminSession();
        jdbc.update("INSERT INTO qna_questions (user_id, title, content, is_secret) VALUES ('traveler1', '비밀 문의', '내용', 1)");
        int qnaId = count("SELECT qna_id FROM qna_questions WHERE title = '비밀 문의'");

        mockMvc.perform(get("/api/admin/qna?answered=false&page=1&size=50").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.qnaId==" + qnaId + ")].title").value("비밀 문의"));
        mockMvc.perform(get("/api/admin/qna/" + qnaId).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("내용"));
        // 사용자 API 에서는 관리자 역할이어도 비밀글이 가려진다
        MockHttpSession asUser = new MockHttpSession();
        asUser.setAttribute(SessionConst.LOGIN_MEMBER, member("admin", "ADMIN"));
        mockMvc.perform(get("/api/qna/" + qnaId).session(asUser)).andExpect(status().isForbidden());

        mockMvc.perform(post("/api/admin/qna/" + qnaId + "/answers").session(session)
                .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"답변이에요\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.answerId").isNumber());

        assertEquals("admin", jdbc.queryForObject("SELECT user_id FROM qna_answers WHERE qna_id = ?", String.class, qnaId));
        assertEquals(1, count("SELECT COUNT(*) FROM admin_logs WHERE action = 'ANSWER_CREATE' AND admin_id = 'admin'"));
        mockMvc.perform(get("/api/admin/qna?answered=false&page=1&size=50").session(session))
                .andExpect(jsonPath("$.items[?(@.qnaId==" + qnaId + ")]").isEmpty());
    }

    @Test
    void 콘텐츠_목록은_네_종류_모두_조회되고_잘못된_종류는_400() throws Exception {
        MockHttpSession session = adminSession();

        for (String type : new String[] { "board", "comment", "hotplace", "qna" }) {
            mockMvc.perform(get("/api/admin/contents?type=" + type + "&page=1&size=5").session(session))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items").isArray())
                    .andExpect(jsonPath("$.total").isNumber());
        }
        mockMvc.perform(get("/api/admin/contents?type=comment&page=1&size=5").session(session))
                .andExpect(jsonPath("$.items[0].parentId").isNumber());
        mockMvc.perform(get("/api/admin/contents?type=members").session(session))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/contents?type=board&keyword=%25%27%3B--").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
    }
}
