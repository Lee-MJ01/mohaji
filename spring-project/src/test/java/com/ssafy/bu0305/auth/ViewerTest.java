package com.ssafy.bu0305.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import com.ssafy.bu0305.config.SessionConst;
import com.ssafy.bu0305.model.dto.Member;

/** 시청자 판정 : 회원·비회원 키, 사람이 아닌 요청 거르기 */
class ViewerTest {

    private static final String CHROME = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0 Safari/537.36";

    private MockHttpServletRequest request(String ua) {
        MockHttpServletRequest req = new MockHttpServletRequest();
        if (ua != null) {
            req.addHeader("User-Agent", ua);
        }
        return req;
    }

    @Test
    void 로그인_회원은_회원ID_키() {
        MockHttpServletRequest req = request(CHROME);
        Member m = new Member();
        m.setUserId("ssafy");
        req.getSession(true).setAttribute(SessionConst.LOGIN_MEMBER, m);

        Viewer v = Viewer.from(req);

        assertEquals("m:ssafy", v.key());
        assertTrue(v.countable());
    }

    @Test
    void 비로그인은_세션ID_키() {
        MockHttpServletRequest req = request(CHROME);

        Viewer v = Viewer.from(req);

        assertEquals("s:" + req.getSession(false).getId(), v.key());
        assertTrue(v.countable());
    }

    @Test
    void 봇과_빈_User_Agent는_세지_않고_세션도_만들지_않는다() {
        for (String ua : new String[] { null, " ", "Googlebot/2.1", "curl/8.4.0", "python-requests/2.32", "Java/21" }) {
            MockHttpServletRequest req = request(ua);
            Viewer v = Viewer.from(req);
            assertFalse(v.countable(), "UA=" + ua);
            assertNull(req.getSession(false), "UA=" + ua);
        }
    }

    @Test
    void 미리보기_수정폼_읽기는_세지_않는다() {
        MockHttpServletRequest req = request(CHROME);
        req.addHeader("X-No-View", "1");

        assertFalse(Viewer.from(req).countable());
    }

    @Test
    void 브라우저_미리_가져오기는_세지_않는다() {
        MockHttpServletRequest req = request(CHROME);
        req.addHeader("Sec-Purpose", "prefetch;prerender");

        assertFalse(Viewer.from(req).countable());
    }
}
