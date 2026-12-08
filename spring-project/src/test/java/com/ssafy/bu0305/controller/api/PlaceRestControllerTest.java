package com.ssafy.bu0305.controller.api;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.ssafy.bu0305.auth.LoginMemberArgumentResolver;
import com.ssafy.bu0305.exception.ApiExceptionHandler;
import com.ssafy.bu0305.model.service.PlaceService;

class PlaceRestControllerTest {
    private final PlaceService places = mock(PlaceService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new PlaceRestController(places))
            .setCustomArgumentResolvers(new LoginMemberArgumentResolver())
            .setControllerAdvice(new ApiExceptionHandler())
            .build();

    @Test
    void guestCanCheckAvailability() throws Exception {
        when(places.available()).thenReturn(true, false);
        mvc.perform(get("/api/places/status")).andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(true));
        mvc.perform(get("/api/places/status")).andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(false));
    }

    @Test
    void guestCannotSearchOrReverse() throws Exception {
        mvc.perform(get("/api/places/search").param("q", "카페")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/places/reverse").param("lat", "35.2").param("lng", "129.0"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(places);
    }
}
