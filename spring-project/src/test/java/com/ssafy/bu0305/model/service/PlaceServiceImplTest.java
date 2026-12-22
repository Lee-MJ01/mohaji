package com.ssafy.bu0305.model.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.ssafy.bu0305.config.RouteProperties;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.external.KakaoLocalClient;
import com.ssafy.bu0305.external.KakaoLocalClient.LocalAddress;
import com.ssafy.bu0305.external.KakaoLocalClient.LocalPlace;
import com.ssafy.bu0305.model.dto.Gugun;
import com.ssafy.bu0305.model.dto.PlaceDtos.PlaceResult;
import com.ssafy.bu0305.model.dto.PlaceDtos.PlaceSearchResponse;
import com.ssafy.bu0305.model.mapper.RegionMapper;

@ExtendWith(MockitoExtension.class)
class PlaceServiceImplTest {

    @Mock
    KakaoLocalClient kakao;
    @Mock
    RegionMapper regionMapper;

    private PlaceServiceImpl service(boolean live) {
        return new PlaceServiceImpl(kakao, new RouteProperties(live ? "k" : ""), regionMapper);
    }

    private static Gugun g(int sido, int code, String name) {
        Gugun x = new Gugun();
        x.setSidoCode(sido);
        x.setGugunCode(code);
        x.setGugunName(name);
        return x;
    }

    @Test
    void 시도_이름은_짧은_이름_긴_이름_특별자치도_모두() {
        assertEquals(1, PlaceServiceImpl.sidoCode("서울"));
        assertEquals(1, PlaceServiceImpl.sidoCode("서울특별시"));
        assertEquals(31, PlaceServiceImpl.sidoCode("경기"));
        assertEquals(35, PlaceServiceImpl.sidoCode("경북"));
        assertEquals(35, PlaceServiceImpl.sidoCode("경상북도"));
        assertEquals(37, PlaceServiceImpl.sidoCode("전북특별자치도"));
        assertEquals(38, PlaceServiceImpl.sidoCode("전라남도"));
        assertEquals(32, PlaceServiceImpl.sidoCode("강원특별자치도"));
        assertEquals(39, PlaceServiceImpl.sidoCode("제주특별자치도"));
        assertEquals(8, PlaceServiceImpl.sidoCode("세종특별자치시"));
        assertEquals(5, PlaceServiceImpl.sidoCode("광주광역시"));
        assertNull(PlaceServiceImpl.sidoCode("도쿄"));
        assertNull(PlaceServiceImpl.sidoCode(null));
    }

    @Test
    void 검색_결과는_시도_구군_코드를_붙이고_숙박은_HOTEL_국외는_뺀다() {
        when(kakao.search(eq("호텔"), eq(37.5), eq(127.0), any(), anyInt(), anyString())).thenReturn(List.of(
                new LocalPlace("1", "수원 호텔", "경기 수원시 팔달구 …", 37.28, 127.01, "호텔", true, "경기", "수원시", 300),
                new LocalPlace("2", "해외", "Tokyo", 35.6, 139.7, "호텔", true, "東京", null, null)));
        when(regionMapper.selectGuguns(31)).thenReturn(List.of(g(31, 12, "성남시"), g(31, 13, "수원시")));
        when(regionMapper.selectSidoName(31)).thenReturn("경기도");

        PlaceSearchResponse res = service(true).search(" 호텔 ", 37.5, 127.0, null);

        assertEquals(1, res.places().size());
        PlaceResult p = res.places().get(0);
        assertEquals(31, p.sidoCode());
        assertEquals(13, p.gugunCode());
        assertEquals("경기도", p.sidoName());
        assertEquals("수원시", p.gugunName());
        assertEquals("HOTEL", p.kind());
        assertEquals(com.ssafy.bu0305.util.GeoUtil.meters(37.5, 127.0, p.lat(), p.lng()), p.distance());
    }

    @Test
    void 같은_검색은_캐시() {
        when(kakao.search(anyString(), any(), any(), any(), anyInt(), anyString())).thenReturn(List.of());
        PlaceServiceImpl s = service(true);
        PlaceSearchResponse first = s.search("없는곳", null, null, null);
        s.search("없는곳", null, null, null);
        verify(kakao, times(1)).search(anyString(), any(), any(), any(), anyInt(), anyString());
        assertEquals("검색 결과가 없어요.", first.notice());
    }

    @Test
    void 지도_범위를_전달하고_범위가_다르면_캐시도_다르다() {
        PlaceServiceImpl s = service(true);
        String first = "128.9,35.0,129.2,35.4";
        String second = "128.8,35.0,129.2,35.4";
        s.search("카페", 35.2, 129.0, first);
        s.search("카페", 35.2, 129.0, first);
        s.search("카페", 35.2, 129.0, second);
        verify(kakao).search(eq("카페"), eq(35.2), eq(129.0), eq(first), anyInt(), anyString());
        verify(kakao).search(eq("카페"), eq(35.2), eq(129.0), eq(second), anyInt(), anyString());
        assertThrows(ApiException.class, () -> s.search("카페", null, null, "129.2,35.0,128.8,35.4"));
        assertThrows(ApiException.class, () -> s.search("카페", null, null, "128.8,35.0,129.2,NaN"));
    }

    @Test
    void 구군_이름을_못_맞추면_가장_가까운_관광지의_구군_시단위는_null() {
        PlaceServiceImpl s = service(true);
        when(regionMapper.selectGuguns(35)).thenReturn(List.of(g(35, 2, "경주시")));
        when(regionMapper.selectNearestGugun(eq(35), anyDouble(), anyDouble())).thenReturn(2);
        assertEquals(2, s.gugun(35, "모르는군", 35.8, 129.2).getGugunCode());

        when(regionMapper.selectGuguns(1)).thenReturn(List.of(g(1, 23, "종로구")));
        assertNull(s.gugun(1, "없는구", 37.5, 127.0));
        verify(regionMapper, never()).selectNearestGugun(eq(1), anyDouble(), anyDouble());
        assertEquals(23, s.gugun(1, "종로구", 37.5, 127.0).getGugunCode());
    }

    @Test
    void 지도_찍기는_주소로_이름을_채우고_바다_국외는_400() {
        when(kakao.reverse(eq(37.579), eq(126.977), anyString())).thenReturn(new LocalAddress("경복궁", "서울 종로구 사직로 161", "서울", "종로구"));
        when(regionMapper.selectGuguns(1)).thenReturn(List.of(g(1, 23, "종로구")));
        when(regionMapper.selectSidoName(1)).thenReturn("서울");
        PlaceServiceImpl s = service(true);

        PlaceResult r = s.reverse(37.579, 126.977);
        assertEquals("경복궁", r.name());
        assertEquals(1, r.sidoCode());
        assertEquals("PLACE", r.kind());
        assertNull(r.kakaoId());

        when(kakao.reverse(eq(35.0), eq(130.0), anyString())).thenReturn(null);
        assertEquals("이 위치는 넣을 수 없어요 (주소가 없는 곳).", assertThrows(ApiException.class, () -> s.reverse(35.0, 130.0)).getMessage());
        assertEquals("이 위치는 넣을 수 없어요 (국내만).", assertThrows(ApiException.class, () -> s.reverse(40.5, 127.0)).getMessage());
    }

    @Test
    void 검색어_길이_검사와_키_없으면_빈_목록() {
        assertTrue(service(true).available());
        assertFalse(service(false).available());
        assertThrows(ApiException.class, () -> service(true).search(" ", null, null, null));
        assertThrows(ApiException.class, () -> service(true).search("가".repeat(51), null, null, null));
        PlaceSearchResponse res = service(false).search("호텔", null, null, null);
        assertFalse(res.live());
        assertTrue(res.places().isEmpty());
        assertEquals(PlaceServiceImpl.NOT_LIVE, res.notice());
        verify(kakao, never()).search(anyString(), any(), any(), any(), anyInt(), anyString());
    }

    @Test
    void 같은_캐시를_써도_역지오코딩_좌표는_각_요청에서_온다() {
        when(kakao.reverse(37.579, 126.977, "k"))
                .thenReturn(new LocalAddress("경복궁", "서울 종로구", "서울", "종로구"));
        when(regionMapper.selectGuguns(1)).thenReturn(List.of());
        PlaceServiceImpl s = service(true);

        assertEquals(37.579001, s.reverse(37.579001, 126.977).lat());
        assertEquals(37.579004, s.reverse(37.579004, 126.977).lat());
        verify(kakao, times(1)).reverse(eq(37.579), eq(126.977), anyString());
    }

}
