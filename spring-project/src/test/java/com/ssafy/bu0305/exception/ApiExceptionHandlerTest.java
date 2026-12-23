package com.ssafy.bu0305.exception;

import static org.hamcrest.Matchers.is;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.ssafy.bu0305.controller.api.NewsRestController;
import com.ssafy.bu0305.controller.api.RoomRestController;
import com.ssafy.bu0305.controller.api.SunRestController;
import com.ssafy.bu0305.model.service.NewsService;
import com.ssafy.bu0305.room.RoomService;

/** 잘못된 요청은 500 이 아니라 4xx 이고, 내부 타입 이름을 보여 주지 않는다 */
class ApiExceptionHandlerTest {

    private final MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new SunRestController(), new NewsRestController(mock(NewsService.class)),
                    new RoomRestController(mock(RoomService.class)))
            .setControllerAdvice(new ApiExceptionHandler()).build();

    private void expect(MockHttpServletRequestBuilder request, ResultMatcher status) throws Exception {
        mvc.perform(request).andExpect(status).andExpect(jsonPath("$.message", is("요청 값이 올바르지 않아요.")));
    }

    @Test
    void missingParameter_400() throws Exception {
        expect(get("/api/sun"), status().isBadRequest());
    }

    @Test
    void unsupportedBody_415() throws Exception {
        expect(post("/api/rooms").contentType(MediaType.TEXT_PLAIN).content("x"), status().isUnsupportedMediaType());
    }

    @Test
    void bindingFailure_hidesInternalMessage() throws Exception {
        expect(get("/api/news").param("page", "99999999999"), status().isBadRequest());
    }
}
