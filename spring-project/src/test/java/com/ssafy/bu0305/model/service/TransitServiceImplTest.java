package com.ssafy.bu0305.model.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.config.EnjoyTripProperties;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.config.RouteProperties;
import com.ssafy.bu0305.external.KakaoRouteClient;
import com.ssafy.bu0305.external.TagoClient;
import com.ssafy.bu0305.model.dto.TransitDtos.Located;
import com.ssafy.bu0305.model.dto.TransitDtos.Station;
import com.ssafy.bu0305.model.dto.TransitDtos.StationsResponse;
import com.ssafy.bu0305.model.dto.TransitDtos.TimetableResponse;
import com.ssafy.bu0305.model.dto.TransitDtos.TransitOption;

class TransitServiceImplTest {

    private final TagoClient tago = mock(TagoClient.class);
    private final KakaoRouteClient kakao = mock(KakaoRouteClient.class);

    private TransitServiceImpl service(String key) {
        return service(key, "");
    }

    private TransitServiceImpl service(String key, String kakaoKey) {
        TransitServiceImpl.paceMs = 0; // 테스트에서는 호출 간격·재시도 대기 없이
        TransitServiceImpl.RETRY_MS = 0;
        return new TransitServiceImpl(tago, new EnjoyTripProperties(new EnjoyTripProperties.Api("", key, false),
                new EnjoyTripProperties.Upload("./uploads")), kakao, new RouteProperties(kakaoKey));
    }

    @Test
    void 공항은_내장_표로_찾아_카카오_키가_없어도_좌표가_나온다() {
        TransitServiceImpl s = service("k", ""); // 카카오 키 없음
        Located gimpo = s.locate("AIR", "김포국제공항", null, null);
        assertTrue(gimpo.found());
        assertEquals(37.55868, gimpo.lat());
        assertTrue(s.locate("AIR", "김포", null, null).found());
        assertTrue(s.locate("AIR", "포항경주공항", null, null).found());
        assertTrue(s.locate("AIR", "포항", null, null).found());
        assertFalse(s.locate("AIR", "없는공항", null, null).found());
        verifyNoInteractions(kakao);
    }

    @Test
    void 카카오가_한_번_실패하면_다시_시도한다() {
        when(kakao.keyword(eq("서울역"), eq(null), eq(0), eq("kk")))
                .thenThrow(new com.ssafy.bu0305.exception.ExternalApiException("x"))
                .thenReturn(new KakaoRouteClient.Place("서울역", 37.554, 126.970));

        Located l = service("k", "kk").locate("TRAIN", "서울", null, null);

        assertTrue(l.found());
        verify(kakao, times(2)).keyword(eq("서울역"), eq(null), eq(0), eq("kk"));
    }

    @Test
    void 역_이름을_카카오_검색어로() {
        assertEquals("서울역", TransitServiceImpl.searchQuery("TRAIN", "서울"));
        assertEquals("서울역", TransitServiceImpl.searchQuery("TRAIN", "서울역"));
        assertEquals("서울경부 고속버스터미널", TransitServiceImpl.searchQuery("EXPRESS", "서울경부"));
        assertEquals("경주 시외버스터미널", TransitServiceImpl.searchQuery("INTERCITY", "경주(역부)"));
        assertEquals("전주시외터미널", TransitServiceImpl.searchQuery("INTERCITY", "전주시외터미널"));
        assertEquals("김포국제공항", TransitServiceImpl.searchQuery("AIR", "김포국제공항"));
        assertEquals("양양공항", TransitServiceImpl.searchQuery("AIR", "양양"));
    }

    @Test
    void 역_좌표는_블록_주변에서_먼저_없으면_전국에서_찾고_캐시() {
        when(kakao.keyword(eq("부산역"), any(), eq(20000), eq("kk"))).thenReturn(null);
        when(kakao.keyword(eq("부산역"), eq(null), eq(0), eq("kk"))).thenReturn(new KakaoRouteClient.Place("부산역", 35.115, 129.041));
        TransitServiceImpl s = service("k", "kk");

        Located l = s.locate("TRAIN", "부산", 35.1, 129.0);
        s.locate("TRAIN", "부산", 35.1, 129.0);

        assertTrue(l.found());
        assertEquals(35.115, l.lat());
        verify(kakao, times(1)).keyword(eq("부산역"), eq(null), eq(0), eq("kk"));
        assertFalse(service("k", "").locate("TRAIN", "부산", null, null).found()); // 카카오 키 없음
    }

    private Station st(String id, String name, String city) {
        return new Station(id, name, city, false);
    }

    private LocalDate tomorrow() {
        return LocalDate.now(TransitServiceImpl.SEOUL).plusDays(1);
    }

    @Test
    void 지역_이름_어간() {
        assertEquals("경주", TransitServiceImpl.stem("경주시"));
        assertEquals("세종", TransitServiceImpl.stem("세종특별자치시"));
        assertEquals("서울", TransitServiceImpl.stem("서울특별시"));
        assertEquals("양양", TransitServiceImpl.stem("양양군"));
        assertEquals("경상북도", TransitServiceImpl.stem("경상북도"));
        assertEquals("중구", TransitServiceImpl.stem("중구")); // 두 글자는 그대로
    }

    @Test
    void 시도_이름_정규화() {
        for (String n : new String[] { "경상북도", "경북", "경산북도" }) {
            assertEquals("경북", TransitServiceImpl.sidoNorm(n));
        }
        assertEquals("전북", TransitServiceImpl.sidoNorm("전북특별자치도"));
        assertEquals("전남", TransitServiceImpl.sidoNorm("전라남도"));
        assertEquals("경기", TransitServiceImpl.sidoNorm("경기도"));
        assertEquals("강원", TransitServiceImpl.sidoNorm("강원특별자치도"));
        assertEquals("서울", TransitServiceImpl.sidoNorm("서울특별시"));
    }

    @Test
    void 시외버스는_시도_표기가_달라도_맞춘다() {
        when(tago.intercityTerminals(anyString())).thenReturn(List.of(st("1", "경주시외", "경북"), st("2", "경주(역부)", "경상북도"), st("3", "경주", "경상남도")));

        assertEquals(List.of("1", "2"), service("k").stations("INTERCITY", 35, "경주시", "경상북도", null).stations().stream().map(Station::id).toList());
    }

    @Test
    void 열차는_시군_블록이면_그_이름이_든_역을_먼저_나머지는_뒤에() {
        when(tago.trainStations(eq("37"), anyString())).thenReturn(List.of(st("A", "포항", "35"), st("B", "신경주", "35"), st("C", "경주", "35")));

        StationsResponse r = service("k").stations("TRAIN", 35, "경주시", "경상북도", null);

        assertEquals(List.of("경주", "신경주", "포항"), r.stations().stream().map(Station::name).toList()); // 이름이 같은 "경주" 먼저
        assertEquals(List.of(true, true, false), r.stations().stream().map(Station::recommended).toList());
    }

    @Test
    void 시_단위_블록이면_이름이_지역과_같은_역을_맨_앞에() {
        when(tago.trainStations(eq("21"), anyString())).thenReturn(List.of(st("A", "구포", null), st("B", "부산", null), st("C", "사상", null)));

        assertEquals(List.of("부산", "구포", "사상"),
                service("k").stations("TRAIN", 6, "부산", "부산", null).stations().stream().map(Station::name).toList());
    }

    @Test
    void 고속버스는_이름에_지역이_든_터미널만_추천하고_목록은_하루_캐시() {
        when(tago.expressTerminals(anyString())).thenReturn(List.of(st("1", "서울경부", null), st("2", "센트럴시티(서울)", null), st("3", "부산", null)));
        TransitServiceImpl s = service("k");

        StationsResponse r = s.stations("EXPRESS", 1, "서울", "서울", null);
        s.stations("EXPRESS", 6, "부산", "부산", null);

        assertEquals(List.of("서울경부", "센트럴시티(서울)"), r.stations().stream().map(Station::name).toList());
        verify(tago, times(1)).expressTerminals(anyString());
    }

    @Test
    void 같은_이름_터미널은_하나로_보여주고_시간표는_모든_ID를_물어_합친다() {
        // 2026-12-04 실측 : 진주는 NAEK720·NAEK722 두 ID, 서울경부→진주 노선은 722 에만 있다
        when(tago.expressTerminals(anyString())).thenReturn(List.of(st("NAEK010", "서울경부", null), st("NAEK720", "진주", null), st("NAEK722", "진주", null)));
        LocalDate today = LocalDate.now(TransitServiceImpl.SEOUL);
        TransitOption o = new TransitOption("EXPRESS", "우등", null, "서울경부", "진주", today.atTime(9, 0), null, 220, 30000);
        when(tago.timetable(eq("EXPRESS"), eq("NAEK010"), eq("NAEK722"), eq(today), any(), any(), any())).thenReturn(List.of(o));
        TransitServiceImpl s = service("k");

        assertEquals(List.of("NAEK720"), s.stations("EXPRESS", null, "진주", "경상남도", null).stations().stream().map(Station::id).toList());
        TimetableResponse t = s.timetable("EXPRESS", "NAEK010", "NAEK720", today.plusDays(5), null, null);
        assertEquals(1, t.options().size());
        assertEquals(today.plusDays(5).atTime(9, 0), t.options().get(0).depTime());
    }

    @Test
    void 노선_찾기는_편이_있는_터미널_쌍을_편_많은_순으로_없으면_안내() {
        when(tago.expressTerminals(anyString())).thenReturn(List.of(st("A1", "서울경부", null), st("A2", "센트럴시티(서울)", null),
                st("B1", "전주", null), st("C1", "대구용계", null)));
        LocalDate today = LocalDate.now(TransitServiceImpl.SEOUL);
        TransitOption o = new TransitOption("EXPRESS", "우등", null, "센트럴시티(서울)", "전주", today.atTime(7, 0), null, 160, 20000);
        when(tago.timetable(eq("EXPRESS"), eq("A2"), eq("B1"), eq(today), any(), any(), any())).thenReturn(List.of(o, o));
        TransitServiceImpl s = service("k");

        var r = s.routes("EXPRESS", 1, "서울", "서울특별시", null, "전주시", "전북특별자치도");
        assertEquals(1, r.pairs().size());
        assertEquals("센트럴시티(서울)", r.pairs().get(0).fromName());
        assertEquals("A2", r.pairs().get(0).fromId());

        var none = s.routes("EXPRESS", 1, "서울", "서울특별시", null, "대구", "대구광역시");
        assertTrue(none.pairs().isEmpty());
        assertTrue(none.notice().contains("직행 고속버스"));
        var noTerminal = s.routes("EXPRESS", 1, "서울", "서울특별시", null, "통영시", "경상남도");
        assertTrue(noTerminal.notice().contains("통영"));
    }

    @Test
    void TAGO_호출이_한_번_실패하면_다시_묻는다() {
        LocalDate today = LocalDate.now(TransitServiceImpl.SEOUL);
        TransitOption o = new TransitOption("EXPRESS", "우등", null, "A", "B", today.atTime(8, 0), null, 100, 10000);
        when(tago.expressTerminals(anyString())).thenReturn(List.of(st("A1", "A", null), st("B1", "B", null)));
        when(tago.timetable(eq("EXPRESS"), eq("A1"), eq("B1"), eq(today), any(), any(), any()))
                .thenThrow(new com.ssafy.bu0305.exception.ExternalApiException("429")).thenReturn(List.of(o));

        assertEquals(1, service("k").timetable("EXPRESS", "A1", "B1", today, null, null).options().size());
    }

    @Test
    void 방위가_붙은_큰_터미널도_앞_순위() {
        assertEquals(1, TransitServiceImpl.rank("동대구", "대구"));
        assertEquals(1, TransitServiceImpl.rank("동서울", "서울"));
        assertEquals(1, TransitServiceImpl.rank("대구용계", "대구"));
        assertEquals(2, TransitServiceImpl.rank("센트럴시티(서울)", "서울"));
        assertEquals(2, TransitServiceImpl.rank("동대구혁신", "대구"));
    }

    @Test
    void 시외버스는_시도도_맞아야_추천() {
        when(tago.intercityTerminals(anyString())).thenReturn(List.of(st("1", "광주", "경기도"), st("2", "광주", "광주광역시")));

        assertEquals(List.of("2"), service("k").stations("INTERCITY", 5, "광주", "광주", null).stations().stream().map(Station::id).toList());
    }

    @Test
    void 공항은_이름_또는_별칭으로() {
        when(tago.airports(anyString())).thenReturn(List.of(st("NAARKSS", "김포국제공항", null), st("NAARKTH", "포항경주공항", null)));
        TransitServiceImpl s = service("k");

        assertEquals("NAARKSS", s.stations("AIR", 1, "서울", "서울", null).stations().get(0).id());
        assertEquals("NAARKTH", s.stations("AIR", 35, "경주시", "경상북도", null).stations().get(0).id());
    }

    @Test
    void 검색어가_있으면_전체에서_이름으로() {
        when(tago.expressTerminals(anyString())).thenReturn(List.of(st("1", "동서울", null), st("2", "서울경부", null), st("3", "부산", null)));

        assertEquals(List.of("1", "2"), service("k").stations("EXPRESS", null, "부산", "부산", "서울").stations().stream().map(Station::id).toList());
    }

    @Test
    void 키가_없으면_TAGO를_부르지_않는다() {
        TransitServiceImpl s = service("");
        assertFalse(s.stations("TRAIN", 1, "서울", "서울", null).live());
        TimetableResponse t = s.timetable("TRAIN", "NAT010000", "NAT014445", tomorrow(), null, null);
        assertEquals(TransitServiceImpl.NO_KEY, t.notice());
        verifyNoInteractions(tago);
    }

    @Test
    void 시간표는_출발_시각순_빈_날은_안내() {
        TransitOption late = new TransitOption("TRAIN", "KTX", "3", "서울", "부산", LocalDateTime.of(2026, 12, 1, 9, 0), null, null, null);
        TransitOption early = new TransitOption("TRAIN", "KTX", "1", "서울", "부산", LocalDateTime.of(2026, 12, 1, 5, 0), null, null, null);
        when(tago.timetable(eq("TRAIN"), any(), any(), any(), any(), any(), any())).thenReturn(List.of(late, early));
        when(tago.timetable(eq("AIR"), any(), any(), any(), any(), any(), any())).thenReturn(List.of());

        TimetableResponse t = service("k").timetable("TRAIN", "NAT010000", "NAT014445", tomorrow(), null, null);
        assertEquals(List.of("1", "3"), t.options().stream().map(TransitOption::vehicleNo).toList());
        assertEquals(null, t.notice());

        assertEquals(TransitServiceImpl.NO_SERVICE, service("k").timetable("AIR", "NAARKSS", "NAARKPK", tomorrow(), null, null).notice());
    }

    @Test
    void 지난_날짜는_TAGO를_부르지_않고_안내() {
        TransitServiceImpl s = service("k");
        assertEquals(TransitServiceImpl.PAST_DATE, s.timetable("TRAIN", "A1", "B2", tomorrow().minusDays(3), null, null).notice());
        verifyNoInteractions(tago);
    }

    @Test
    void 시외버스_다른_날은_오늘_배차를_참고_시간표로_날짜를_옮겨_보여준다() {
        LocalDate today = LocalDate.now(TransitServiceImpl.SEOUL);
        LocalDate trip = today.plusDays(10);
        TransitOption night = new TransitOption("INTERCITY", "일반", null, "A", "B", today.atTime(23, 30), today.plusDays(1).atTime(1, 10), 100, 15000);
        when(tago.timetable(eq("INTERCITY"), any(), any(), eq(today), any(), any(), any())).thenReturn(List.of(night));

        TimetableResponse t = service("k").timetable("INTERCITY", "A1", "B2", trip, null, null);

        assertEquals(today, t.referenceDate());
        assertEquals(trip.atTime(23, 30), t.options().get(0).depTime());
        assertEquals(trip.plusDays(1).atTime(1, 10), t.options().get(0).arrTime()); // 자정을 넘는 도착도 그대로
        assertTrue(t.notice().contains("당일 배차만") && t.notice().contains("실제 예매 시간표"));
        verify(tago, never()).timetable(eq("INTERCITY"), any(), any(), eq(trip), any(), any(), any()); // 그 날짜는 묻지 않는다
    }

    @Test
    void 고속버스는_어느_날이든_오늘_시간표를_기준으로_오늘도_없으면_안내() {
        LocalDate today = LocalDate.now(TransitServiceImpl.SEOUL);
        TransitOption ref = new TransitOption("EXPRESS", "우등", null, "서울경부", "부산", today.atTime(7, 0), null, 255, 43300);
        when(tago.timetable(eq("EXPRESS"), eq("NAEK010"), any(), eq(today), any(), any(), any())).thenReturn(List.of(ref));
        TransitServiceImpl s = service("k");

        TimetableResponse near = s.timetable("EXPRESS", "NAEK010", "NAEK700", today.plusDays(1), null, null);
        assertEquals(today, near.referenceDate());
        assertEquals(today.plusDays(1).atTime(7, 0), near.options().get(0).depTime());
        assertTrue(near.notice().contains("매일 같은 시각") && near.notice().contains("실제 예매 시간표"));

        TimetableResponse same = s.timetable("EXPRESS", "NAEK010", "NAEK700", today, null, null);
        assertEquals(today.atTime(7, 0), same.options().get(0).depTime());

        TimetableResponse far = s.timetable("EXPRESS", "NAEK010", "NAEK700", today.plusDays(20), null, null);
        assertEquals(today.plusDays(20).atTime(7, 0), far.options().get(0).depTime());
        verify(tago, never()).timetable(eq("EXPRESS"), any(), any(), eq(today.plusDays(1)), any(), any(), any());

        TimetableResponse none = s.timetable("EXPRESS", "NAEK999", "NAEK700", today.plusDays(20), null, null);
        assertEquals(TransitServiceImpl.EXPRESS_NONE, none.notice());
        assertTrue(none.options().isEmpty());
    }

    @Test
    void 수단이나_역_ID가_잘못되면_400() {
        TransitServiceImpl s = service("k");
        assertThrows(ApiException.class, () -> s.stations("SHIP", 1, "서울", "서울", null));
        assertThrows(ApiException.class, () -> s.timetable("TRAIN", "NAT01&x=1", "NAT014445", tomorrow(), null, null));
        assertTrue(TransitServiceImpl.TAGO_MODES.contains("AIR"));
    }

    @Test
    void 같은_시간표_캐시에서도_누락된_역_이름은_현재_요청으로_채운다() {
        LocalDate date = LocalDate.now(java.time.ZoneId.of("Asia/Seoul")).plusDays(1);
        var option = new TransitOption("TRAIN", "KTX", "001", null, null, date.atTime(10, 0),
                date.atTime(12, 0), 120, 50000);
        when(tago.timetable("TRAIN", "FROM", "TO", date, null, null, "key")).thenReturn(List.of(option));
        TransitServiceImpl s = service("key");

        assertEquals("첫 출발역", s.timetable("TRAIN", "FROM", "TO", date, "첫 출발역", "첫 도착역")
                .options().getFirst().depName());
        var second = s.timetable("TRAIN", "FROM", "TO", date, "둘째 출발역", "둘째 도착역").options().getFirst();
        assertEquals("둘째 출발역", second.depName());
        assertEquals("둘째 도착역", second.arrName());
        verify(tago).timetable("TRAIN", "FROM", "TO", date, null, null, "key");
    }

}
