package com.ssafy.bu0305.controller.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.ssafy.bu0305.auth.LoginMemberArgumentResolver;
import com.ssafy.bu0305.exception.ApiExceptionHandler;
import com.ssafy.bu0305.model.dto.RouteDtos.LegsResponse;
import com.ssafy.bu0305.model.service.GuestRouteLimiter;
import com.ssafy.bu0305.model.service.RouteService;

class RouteRestControllerTest {
    private final RouteService routes = mock(RouteService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new RouteRestController(routes, new GuestRouteLimiter()))
            .setCustomArgumentResolvers(new LoginMemberArgumentResolver())
            .setControllerAdvice(new ApiExceptionHandler())
            .build();

    @Test
    void guestCanGetLegs() throws Exception {
        when(routes.legs(any())).thenReturn(new LegsResponse(List.of(), false));
        mvc.perform(post("/api/routes/legs").contentType(MediaType.APPLICATION_JSON).content("{\"legs\":[]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.live").value(false));
    }

    @Test
    void guestCannotGetOptionsOrOptimize() throws Exception {
        for (String path : List.of("/api/routes/options", "/api/routes/optimize")) {
            mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isUnauthorized());
        }
        verifyNoInteractions(routes);
    }

    @Test
    void rejectsMoreThanFortyLegsBeforeCalculation() throws Exception {
        String legs = String.join(",", Collections.nCopies(41, "{}"));
        mvc.perform(post("/api/routes/legs").contentType(MediaType.APPLICATION_JSON).content("{\"legs\":[" + legs + "]}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(routes);
    }
}
