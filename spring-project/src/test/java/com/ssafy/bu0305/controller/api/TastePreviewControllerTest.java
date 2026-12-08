package com.ssafy.bu0305.controller.api;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.ssafy.bu0305.exception.ApiExceptionHandler;
import com.ssafy.bu0305.taste.TasteMapper;
import com.ssafy.bu0305.taste.TasteServiceImpl;

class TastePreviewControllerTest {
    private final TasteMapper mapper = mock(TasteMapper.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new TasteRestController(new TasteServiceImpl(mapper)))
            .setControllerAdvice(new ApiExceptionHandler())
            .build();

    @Test
    void 비회원_미리보기는_답과_점수를_돌려주고_저장하지_않는다() throws Exception {
        mvc.perform(post("/api/taste/preview").contentType(MediaType.APPLICATION_JSON)
                .content("{\"answers\":\"AAAAAAAAAAAA\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").isEmpty())
                .andExpect(jsonPath("$.answers").value("AAAAAAAAAAAA"))
                .andExpect(jsonPath("$.typeName").isString())
                .andExpect(jsonPath("$.scores.pace").value(0));
        verifyNoInteractions(mapper);
    }

    @Test
    void 고른_답이_적으면_저장과_같은_400을_돌려준다() throws Exception {
        mvc.perform(post("/api/taste/preview").contentType(MediaType.APPLICATION_JSON)
                .content("{\"answers\":\"AA----------\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("적어도 6개는 골라 주세요."));
        verifyNoInteractions(mapper);
    }
}
