package com.ssafy.bu0305.controller.api;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.ssafy.bu0305.auth.MemberSessionRegistry;
import com.ssafy.bu0305.config.CrossSiteRequestFilter;
import com.ssafy.bu0305.config.RequestBudget;
import com.ssafy.bu0305.exception.ApiExceptionHandler;
import com.ssafy.bu0305.model.service.MemberService;

class MemberPublicSecurityTest {

    private final MemberService members = mock(MemberService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new MemberRestController(
            members, mock(MemberSessionRegistry.class), new RequestBudget(Clock.systemUTC())))
            .setControllerAdvice(new ApiExceptionHandler())
            .addFilters(new CrossSiteRequestFilter(false)).build();

    @Test
    void 비밀번호_찾기는_본문이_깨져도_503을_반환한다() throws Exception {
        mvc.perform(post("/api/members/find-pw").contentType(MediaType.APPLICATION_JSON).content("{broken"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value(
                        "지금은 비밀번호 찾기를 제공하지 않아요. 로그인한 상태에서는 마이페이지에서 바꿀 수 있어요."));
        verifyNoInteractions(members);
    }

    @Test
    void 회원가입은_JSON_boolean_true_동의만_받는다() throws Exception {
        for (String body : new String[] { "{}", "{\"agreedTerms\":false}", "{\"agreedTerms\":\"true\"}" }) {
            mvc.perform(post("/api/members").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("이용약관과 개인정보 처리방침에 동의해 주세요."));
        }
        verifyNoInteractions(members);
        mvc.perform(post("/api/members").contentType(MediaType.APPLICATION_JSON).content("{\"agreedTerms\":true}"))
                .andExpect(status().isCreated());
    }

    @Test
    void 같은_사이트의_다른_출처와_헤더가_없는_교차출처를_거절한다() throws Exception {
        mvc.perform(post("/api/members/find-pw").header("Sec-Fetch-Site", "same-site"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/members/find-pw").header("Origin", "http://outside.test"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/members/find-pw").header("Origin", "http://localhost"))
                .andExpect(status().isServiceUnavailable());
    }
}
