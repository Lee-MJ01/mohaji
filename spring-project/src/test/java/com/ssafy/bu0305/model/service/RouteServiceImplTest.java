package com.ssafy.bu0305.model.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.config.RouteProperties;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.exception.ExternalApiException;
import com.ssafy.bu0305.external.KakaoRouteClient;
import com.ssafy.bu0305.model.dto.RouteDtos.LegRequest;
import com.ssafy.bu0305.model.dto.RouteDtos.LegsRequest;
import com.ssafy.bu0305.model.dto.RouteDtos.LegsResponse;
import com.ssafy.bu0305.model.dto.RouteDtos.OptimizeRequest;
import com.ssafy.bu0305.model.dto.RouteDtos.OptimizeResult;
import com.ssafy.bu0305.model.dto.RouteDtos.Point;
import com.ssafy.bu0305.model.dto.RouteDtos.RouteLeg;
import com.ssafy.bu0305.model.dto.RouteDtos.Stop;

class RouteServiceImplTest {

    // 서울시청 → 광화문 (약 0.9km), 서울시청 → 강남역 (약 8.8km)
    private static final Point CITY_HALL = new Point(37.5663, 126.9779);
    private static final Point GWANGHWAMUN = new Point(37.5759, 126.9769);
    private static final Point GANGNAM = new Point(37.4979, 127.0276);

    private final KakaoRouteClient kakao = mock(KakaoRouteClient.class);

    private RouteServiceImpl service(String key) {
        return new RouteServiceImpl(kakao, new RouteProperties(key), RouteStore.NONE);
    }

    private LegsRequest legs(LegRequest... l) {
        return new LegsRequest(List.of(l));
    }

    private RouteLeg live(String mode, int min) {
        return new RouteLeg(mode, min, 1000, null, List.of(), false);
    }

    @Test
    void 키가_없으면_카카오를_부르지_않고_추정값() {
        LegsResponse r = service("").legs(legs(new LegRequest(CITY_HALL, GANGNAM, "CAR")));

        assertFalse(r.live());
        assertTrue(r.legs().get(0).estimated());
        assertEquals(2, r.legs().get(0).path().size());
        verifyNoInteractions(kakao);
    }

    @Test
    void 키가_있으면_카카오_결과를_쓰고_같은_구간은_캐시() {
        when(kakao.route(eq("CAR"), any(), any(), eq("k"))).thenReturn(live("CAR", 21));
        RouteServiceImpl s = service("k");

        LegsResponse r = s.legs(legs(new LegRequest(CITY_HALL, GANGNAM, "CAR")));
        s.legs(legs(new LegRequest(CITY_HALL, GANGNAM, "CAR")));

        assertTrue(r.live());
        assertEquals(21, r.legs().get(0).minutes());
        assertFalse(r.legs().get(0).estimated());
        verify(kakao, times(1)).route(eq("CAR"), any(), any(), eq("k"));
    }

    /** 메모리에 보관하는 store (서버를 다시 켠 것처럼 service 를 새로 만들어도 남는다) */
    private static final class MapStore implements RouteStore {
        final java.util.Map<String, RouteLeg> saved = new java.util.HashMap<>();

        @Override
        public java.util.Optional<RouteLeg> find(String key) {
            return java.util.Optional.ofNullable(saved.get(key));
        }

        @Override
        public void save(String key, RouteLeg leg) {
            saved.put(key, leg);
        }
    }

    @Test
    void 받은_경로는_저장하고_서버를_다시_켜도_카카오를_다시_부르지_않는다() {
        when(kakao.route(eq("CAR"), any(), any(), eq("k"))).thenReturn(live("CAR", 21));
        MapStore store = new MapStore();

        new RouteServiceImpl(kakao, new RouteProperties("k"), store).legs(legs(new LegRequest(CITY_HALL, GANGNAM, "CAR")));
        RouteLeg again = new RouteServiceImpl(kakao, new RouteProperties("k"), store)
                .legs(legs(new LegRequest(CITY_HALL, GANGNAM, "CAR"))).legs().get(0);

        assertEquals(1, store.saved.size());
        assertEquals(21, again.minutes());
        assertFalse(again.estimated());
        verify(kakao, times(1)).route(eq("CAR"), any(), any(), eq("k"));
    }

    @Test
    void 실패나_경로_없음은_저장하지_않는다() {
        when(kakao.route(eq("CAR"), any(), any(), any())).thenThrow(new ExternalApiException("x"));
        when(kakao.route(eq("TRANSIT"), any(), any(), any())).thenReturn(null);
        MapStore store = new MapStore();
        RouteServiceImpl s = new RouteServiceImpl(kakao, new RouteProperties("k"), store);

        s.legs(legs(new LegRequest(CITY_HALL, GANGNAM, "CAR"), new LegRequest(CITY_HALL, GANGNAM, "TRANSIT")));

        assertTrue(store.saved.isEmpty());
    }

    @Test
    void 가까운데_대중교통_경로가_없으면_도보로_다시_찾는다() {
        when(kakao.route(eq("TRANSIT"), any(), any(), any())).thenReturn(null);
        when(kakao.route(eq("WALK"), any(), any(), any())).thenReturn(live("WALK", 14));

        RouteLeg r = service("k").legs(legs(new LegRequest(CITY_HALL, GWANGHWAMUN, "TRANSIT"))).legs().get(0);

        assertEquals("WALK", r.mode());
        assertEquals(14, r.minutes());
    }

    @Test
    void 카카오_호출이_실패하면_추정값() {
        when(kakao.route(any(), any(), any(), any())).thenThrow(new ExternalApiException("x"));

        RouteLeg r = service("k").legs(legs(new LegRequest(CITY_HALL, GANGNAM, "TRANSIT"))).legs().get(0);

        assertTrue(r.estimated());
        assertEquals("TRANSIT", r.mode());
    }

    @Test
    void 경로_후보_키가_없으면_추정_하나_있으면_카카오_결과를_캐시() {
        var none = service("").options(new com.ssafy.bu0305.model.dto.RouteDtos.OptionsRequest(CITY_HALL, GANGNAM, "TRANSIT"));
        assertFalse(none.live());
        assertEquals(1, none.options().size());
        assertTrue(none.options().get(0).estimated());

        var opt = new com.ssafy.bu0305.model.dto.RouteDtos.RouteOption("CAR", "추천", 25, 11000, null, 14000, null, null, List.of(), List.of(), false);
        when(kakao.options(eq("CAR"), any(), any(), eq("k"))).thenReturn(List.of(opt));
        RouteServiceImpl s = service("k");
        var r = s.options(new com.ssafy.bu0305.model.dto.RouteDtos.OptionsRequest(CITY_HALL, GANGNAM, "CAR"));
        s.options(new com.ssafy.bu0305.model.dto.RouteDtos.OptionsRequest(CITY_HALL, GANGNAM, "CAR"));
        assertEquals("추천", r.options().get(0).label());
        verify(kakao, times(1)).options(eq("CAR"), any(), any(), eq("k"));
    }

    @Test
    void 경로_후보_카카오가_실패하면_추정() {
        when(kakao.options(any(), any(), any(), any())).thenThrow(new ExternalApiException("x"));
        var r = service("k").options(new com.ssafy.bu0305.model.dto.RouteDtos.OptionsRequest(CITY_HALL, GANGNAM, "WALK"));
        assertTrue(r.options().get(0).estimated());
    }

    @Test
    void 좌표나_수단이_잘못되면_400() {
        RouteServiceImpl s = service("");
        assertThrows(ApiException.class, () -> s.legs(legs(new LegRequest(new Point(0, 0), GANGNAM, "CAR"))));
        assertThrows(ApiException.class, () -> s.legs(legs(new LegRequest(CITY_HALL, GANGNAM, "BIKE"))));
    }

    @Test
    void 순서_최적화는_첫_장소를_고정하고_가까운_순서로() {
        // 시청(시작) → 강남 → 광화문 을 시청 → 광화문 → 강남 으로
        List<Stop> stops = List.of(stop(CITY_HALL, false, null), stop(GANGNAM, false, null), stop(GWANGHWAMUN, false, null));

        OptimizeResult r = service("").optimize(new OptimizeRequest("CAR", true, stops));

        assertEquals(List.of(0, 2, 1), r.order());
        assertTrue(r.afterMin() < r.beforeMin());
        assertTrue(r.exact());
    }

    @Test
    void 방문_시각이_있으면_시각_순서를_지킨다() {
        // 강남 09:00, 광화문 15:00 이면 가까운 광화문이 먼저일 수 없다
        List<Stop> stops = List.of(stop(CITY_HALL, false, null), stop(GANGNAM, false, "09:00"), stop(GWANGHWAMUN, false, "15:00:00"));

        assertEquals(List.of(0, 1, 2), service("").optimize(new OptimizeRequest("CAR", true, stops)).order());
    }

    @Test
    void 앞_위치가_있으면_첫_장소도_옮긴다() {
        // 광화문 근처에서 출발 : 강남 → 시청 → 광화문 보다 광화문 → 시청 → 강남 이 빠르다
        List<Stop> stops = List.of(stop(GANGNAM, false, null), stop(CITY_HALL, false, null), stop(GWANGHWAMUN, false, null));
        Point start = new Point(37.5790, 126.9770);

        OptimizeResult r = service("").optimize(new OptimizeRequest("CAR", true, stops, start, null));

        assertEquals(List.of(2, 1, 0), r.order());
        assertTrue(r.afterMin() < r.beforeMin());
    }

    @Test
    void 뒤_위치가_있으면_거기와_가까운_곳으로_끝낸다() {
        // 시청 출발(앞 위치 없음 → 고정), 다음에 강남 쪽으로 가야 하면 광화문을 먼저 들르고 강남으로 끝낸다
        List<Stop> stops = List.of(stop(CITY_HALL, false, null), stop(GANGNAM, false, null), stop(GWANGHWAMUN, false, null));
        Point end = new Point(37.4900, 127.0300);

        OptimizeResult r = service("").optimize(new OptimizeRequest("CAR", true, stops, null, end));

        assertEquals(List.of(0, 2, 1), r.order());
        assertEquals(3, r.order().size()); // 가상 장소는 결과에 없다
    }

    @Test
    void 앞_위치가_있어도_고정한_장소는_제자리() {
        List<Stop> stops = List.of(stop(GANGNAM, true, null), stop(CITY_HALL, false, null), stop(GWANGHWAMUN, false, null));

        OptimizeResult r = service("").optimize(new OptimizeRequest("CAR", true, stops, new Point(37.5790, 126.9770), null));

        assertEquals(0, r.order().get(0));
    }

    @Test
    void 앞뒤_위치가_한국_밖이면_400() {
        List<Stop> stops = List.of(stop(CITY_HALL, false, null), stop(GANGNAM, false, null));
        assertThrows(ApiException.class, () -> service("").optimize(new OptimizeRequest("CAR", true, stops, new Point(0, 0), null)));
    }

    private Stop stop(Point p, boolean pinned, String time) {
        return new Stop(p.lat(), p.lng(), pinned, time);
    }

    @Test
    void 저장_경로는_반올림한_좌표를_쓰고_응답의_양끝은_현재_요청으로_채운다() {
        Point first = new Point(37.566301, 126.9779);
        Point second = new Point(37.566304, 126.9779);
        var path = List.of(new double[] { CITY_HALL.lat(), CITY_HALL.lng() }, new double[] { GANGNAM.lat(), GANGNAM.lng() });
        when(kakao.route("CAR", CITY_HALL, GANGNAM, "k"))
                .thenReturn(new RouteLeg("CAR", 21, 1000, null, path, false));
        MapStore store = new MapStore();
        RouteServiceImpl svc = new RouteServiceImpl(kakao, new RouteProperties("k"), store);

        RouteLeg a = svc.legs(legs(new LegRequest(first, GANGNAM, "CAR"))).legs().getFirst();
        RouteLeg b = svc.legs(legs(new LegRequest(second, GANGNAM, "CAR"))).legs().getFirst();

        assertEquals(first.lat(), a.path().getFirst()[0]);
        assertEquals(second.lat(), b.path().getFirst()[0]);
        assertEquals(CITY_HALL.lat(), store.saved.values().iterator().next().path().getFirst()[0]);
        verify(kakao, times(1)).route("CAR", CITY_HALL, GANGNAM, "k");
    }

}
