package com.ssafy.bu0305.controller.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.ssafy.bu0305.auth.LoginMemberArgumentResolver;
import com.ssafy.bu0305.config.SessionConst;
import com.ssafy.bu0305.model.dto.Member;

class AuthSessionTest {
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new AuthRestController(null, null, null))
            .setCustomArgumentResolvers(new LoginMemberArgumentResolver())
            .build();

    @Test
    void guestGetsNoContentWithoutCreatingSession() throws Exception {
        mvc.perform(get("/api/auth/session"))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""))
                .andExpect(result -> assertThat(result.getRequest().getSession(false)).isNull());
    }

    @Test
    void memberGetsSessionProfile() throws Exception {
        Member member = new Member();
        member.setUserId("traveler1");
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(SessionConst.LOGIN_MEMBER, member);

        mvc.perform(get("/api/auth/session").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value("traveler1"));
    }
}
