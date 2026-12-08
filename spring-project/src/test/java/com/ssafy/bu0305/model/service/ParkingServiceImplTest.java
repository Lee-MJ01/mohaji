package com.ssafy.bu0305.model.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.config.EnjoyTripProperties;
import com.ssafy.bu0305.config.RouteProperties;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.exception.ExternalApiException;
import com.ssafy.bu0305.external.KakaoLocalClient;
import com.ssafy.bu0305.external.KakaoLocalClient.NearPlace;
import com.ssafy.bu0305.model.dto.ParkingDtos.ParkingFee;
import com.ssafy.bu0305.model.dto.ParkingDtos.ParkingResponse;

class ParkingServiceImplTest {

    private static EnjoyTripProperties enjoy(String dataKey) {
        return new EnjoyTripProperties(new EnjoyTripProperties.Api(null, dataKey, false),
                new EnjoyTripProperties.Upload("uploads"));
    }

    @Test
    void 카카오_키가_없으면_live_false와_빈_목록을_돌려준다() {
        KakaoLocalClient kakao = mock(KakaoLocalClient.class);
        ParkingFeeIndex index = mock(ParkingFeeIndex.class);
        ParkingServiceImpl svc = new ParkingServiceImpl(kakao, index, new RouteProperties(""), enjoy(""));

        ParkingResponse res = svc.near(37.5796, 126.9770, 120);

        assertFalse(res.live());
        assertTrue(res.items().isEmpty());
        verifyNoInteractions(kakao, index);
    }

    @Test
    void 카카오_주차장_목록을_30분_캐시하고_색인_요금으로_체류시간별_예상요금을_계산한다() {
        KakaoLocalClient kakao = mock(KakaoLocalClient.class);
        ParkingFeeIndex index = mock(ParkingFeeIndex.class);
        ParkingServiceImpl svc = new ParkingServiceImpl(kakao, index, new RouteProperties("kakao"), enjoy("data"));

        NearPlace near1 = new NearPlace("1", "경복궁 주차장", "서울 종로구 사직로 161", 37.5790, 126.9790, 120,
                "http://place.map.kakao.com/1");
        NearPlace near2 = new NearPlace("2", "미등록 주차장", "서울 종로구 2", 37.5800, 126.9780, 210,
                "http://place.map.kakao.com/2");
        when(kakao.categorySearch("PK6", 37.5796, 126.9770, 500, 5, "kakao")).thenReturn(List.of(near1, near2));

        ParkingFee fee1 = new ParkingFee(false, 30, 1000, 10, 500, 10000);
        // 처음에는 로딩 중(null), 두 번째 요청부터는 색인 적재 완료(fee1) 반환
        when(index.find(near1, "data")).thenReturn(null, fee1, fee1);
        when(index.find(near2, "data")).thenReturn(null);

        ParkingResponse whileLoading = svc.near(37.5796, 126.9770, 60);
        assertTrue(whileLoading.live());
        assertNull(whileLoading.items().get(0).estimatedFee());

        // 같은 좌표(소수 4자리) 재요청 시 카카오 API 는 캐시를 쓰고, 색인 적재 완료 요금은 즉시 반영된다
        ParkingResponse res60 = svc.near(37.57961, 126.97702, 60);
        assertEquals(2500, res60.items().get(0).estimatedFee());
        assertNull(res60.items().get(1).fee());

        ParkingResponse res120 = svc.near(37.57962, 126.97701, 120);
        assertEquals(5500, res120.items().get(0).estimatedFee());
        verify(kakao, times(1)).categorySearch(eq("PK6"), anyDouble(), anyDouble(), anyInt(), anyInt(), anyString());
    }

    @Test
    void 카카오_호출이_실패하면_예외_대신_live_false를_반환한다() {
        KakaoLocalClient kakao = mock(KakaoLocalClient.class);
        ParkingFeeIndex index = mock(ParkingFeeIndex.class);
        ParkingServiceImpl svc = new ParkingServiceImpl(kakao, index, new RouteProperties("kakao"), enjoy(""));

        when(kakao.categorySearch("PK6", 37.5796, 126.9770, 500, 5, "kakao"))
                .thenThrow(new ExternalApiException("장애"));

        ParkingResponse res = svc.near(37.5796, 126.9770, 60);
        assertFalse(res.live());
        assertTrue(res.items().isEmpty());
    }

    @Test
    void 잘못된_좌표나_체류시간은_400을_던진다() {
        ParkingServiceImpl svc = new ParkingServiceImpl(mock(KakaoLocalClient.class), mock(ParkingFeeIndex.class),
                new RouteProperties("kakao"), enjoy(""));
        assertThrows(ApiException.class, () -> svc.near(10.0, 127.0, 60));
        assertThrows(ApiException.class, () -> svc.near(37.5, 127.0, -1));
        assertThrows(ApiException.class, () -> svc.near(37.5, 127.0, 1500));
    }
}
