package com.ssafy.bu0305.controller.api;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.ssafy.bu0305.auth.LoginMemberArgumentResolver;
import com.ssafy.bu0305.config.SessionConst;
import com.ssafy.bu0305.exception.ApiExceptionHandler;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.ParkingDtos.ParkingFee;
import com.ssafy.bu0305.model.dto.ParkingDtos.ParkingLot;
import com.ssafy.bu0305.model.dto.ParkingDtos.ParkingResponse;
import com.ssafy.bu0305.model.service.ParkingService;

class ParkingRestControllerTest {

    private final ParkingService parking = mock(ParkingService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ParkingRestController(parking))
            .setCustomArgumentResolvers(new LoginMemberArgumentResolver())
            .setControllerAdvice(new ApiExceptionHandler())
            .build();

    @Test
    void 비로그인은_주변_주차장_API를_호출할_수_없다() throws Exception {
        mvc.perform(get("/api/parking/near").param("lat", "37.5796").param("lng", "126.9770").param("stay", "120"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(parking);
    }

    @Test
    void 로그인하면_주변_주차장과_예상_주차비를_반환한다() throws Exception {
        Member member = new Member();
        member.setUserId("tester");
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(SessionConst.LOGIN_MEMBER, member);

        ParkingLot lot = new ParkingLot("경복궁 주차장", "서울 종로구 사직로 161", 120, 37.579, 126.979,
                "http://place.map.kakao.com/1", new ParkingFee(false, 30, 1000, 10, 500, 10000), 5500);
        when(parking.near(37.5796, 126.9770, 120)).thenReturn(new ParkingResponse(true, List.of(lot)));

        mvc.perform(get("/api/parking/near").session(session)
                        .param("lat", "37.5796").param("lng", "126.9770").param("stay", "120"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.live").value(true))
                .andExpect(jsonPath("$.items[0].name").value("경복궁 주차장"))
                .andExpect(jsonPath("$.items[0].distance").value(120))
                .andExpect(jsonPath("$.items[0].estimatedFee").value(5500));
    }
}
