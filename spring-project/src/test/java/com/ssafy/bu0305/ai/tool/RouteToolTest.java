package com.ssafy.bu0305.ai.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.ai.chat.model.ToolContext;

import com.ssafy.bu0305.ai.itinerary.StepListener;
import com.ssafy.bu0305.ai.resource.ToolTrace;
import com.ssafy.bu0305.ai.resource.dto.TravelTimeInfo;
import com.ssafy.bu0305.ai.resource.dto.TravelTimeInfo.Ride;
import com.ssafy.bu0305.ai.resource.dto.TravelTimeInfo.Route;
import com.ssafy.bu0305.ai.tool.PlaceFinder.Found;
import com.ssafy.bu0305.ai.tool.PlaceFinder.Spot;
import com.ssafy.bu0305.exception.ExternalApiException;
import com.ssafy.bu0305.model.dto.RouteDtos.OptionsResponse;
import com.ssafy.bu0305.model.dto.RouteDtos.RouteOption;
import com.ssafy.bu0305.model.dto.RouteDtos.RouteStep;
import com.ssafy.bu0305.model.dto.TransitDtos.Located;
import com.ssafy.bu0305.model.dto.TransitDtos.RoutePair;
import com.ssafy.bu0305.model.dto.TransitDtos.RoutesResponse;
import com.ssafy.bu0305.model.dto.TransitDtos.Station;
import com.ssafy.bu0305.model.dto.TransitDtos.StationsResponse;
import com.ssafy.bu0305.model.dto.TransitDtos.TimetableResponse;
import com.ssafy.bu0305.model.dto.TransitDtos.TransitOption;
import com.ssafy.bu0305.model.service.RouteService;
import com.ssafy.bu0305.model.service.TransitService;

/** 이동 시간 도구 : 실제 값·어림값 구분, 겹치는 이름, 도시 사이 대중교통, 제주 (외부 조회는 모의 객체) */
class RouteToolTest {

    private static final Spot GANGNEUNG = new Spot("강릉시청", 37.7519, 128.8761, 32, "강원", "강릉시", "강원특별자치도 강릉시 강릉대로 33", true,
            "'강릉' 기준 지점 : 강릉시청.");
    private static final Spot SOKCHO = new Spot("속초시청", 38.2070, 128.5918, 32, "강원", "속초시", "강원특별자치도 속초시 중앙로 183", true,
            "'속초' 기준 지점 : 속초시청.");
    private static final Spot SEOUL = new Spot("서울역", 37.5547, 126.9707, 1, "서울", "용산구", "서울 용산구 한강대로 405", true,
            "'서울' 기준 지점 : 서울역.");
    private static final Spot SEOUL_STATION = new Spot("서울역", 37.5547, 126.9707, 1, "서울", "용산구", "서울 용산구 한강대로 405", false, null);
    private static final Spot BUSAN = new Spot("부산역", 35.1151, 129.0415, 6, "부산", "동구", "부산 동구 중앙대로 206", true,
            "'부산' 기준 지점 : 부산역.");
    private static final Spot PALACE = new Spot("경복궁", 37.5796, 126.9770, 1, "서울", "종로구", "서울 종로구 사직로 161", false, null);
    private static final Spot JEJU = new Spot("제주국제공항", 33.5071, 126.4934, 39, "제주", "제주시", "제주특별자치도 제주시 공항로 2", true, null);
    private static final Spot SEONGSAN = new Spot("성산일출봉", 33.4581, 126.9425, 39, "제주", "서귀포시", "제주특별자치도 서귀포시 성산읍 일출로 284-12", false, null);
    private static final Spot UDO = new Spot("우도봉", 33.4926, 126.9656, 39, "제주", "제주시", "제주특별자치도 제주시 우도면 우도봉길 105", false, null);

    private final PlaceFinder places = mock(PlaceFinder.class);
    private final RouteService routes = mock(RouteService.class);
    private final TransitService transit = mock(TransitService.class);
    private final ToolTrace trace = new ToolTrace();
    private final List<String> steps = new ArrayList<>();

    @BeforeEach
    void setUp() {
        place("강릉", GANGNEUNG);
        place("속초", SOKCHO);
        place("서울", SEOUL);
        place("서울역", SEOUL_STATION);
        place("부산", BUSAN);
        place("경복궁", PALACE);
        place("제주", JEJU);
        place("성산일출봉", SEONGSAN);
        place("우도봉", UDO);
        // 기본 : 시간표 조회는 되지만 편이 없다
        when(transit.stations(any(), any(), any(), any(), any())).thenReturn(new StationsResponse(List.of(), true));
        when(transit.routes(any(), any(), any(), any(), any(), any(), any())).thenReturn(new RoutesResponse(List.of(), "없음", true));
        when(transit.timetable(any(), any(), any(), any(), any(), any())).thenReturn(new TimetableResponse(List.of(), "없음", true));
    }

    private void place(String name, Spot s) {
        when(places.find(name)).thenReturn(Found.of(s));
    }

    private void route(String mode, RouteOption o) {
        when(routes.options(argThat(r -> r != null && mode.equals(r.mode())))).thenReturn(new OptionsResponse(List.of(o), true));
    }

    private static RouteOption car(int minutes, int meters, Integer toll, Integer taxi) {
        return new RouteOption("CAR", "추천", minutes, meters, toll, taxi, null, null,
                List.of(new RouteStep("ROAD", "동해고속도로", null, null, 40, 60_100, null)), List.of(new double[] { 1, 2 }), false);
    }

    private static RouteOption estimated(String mode, int minutes) {
        return new RouteOption(mode, "추정", minutes, 9000, null, null, null, null, List.of(), List.of(), true);
    }

    private static TransitOption run(String mode, String grade, String from, String to, Integer minutes, Integer fare) {
        return new TransitOption(mode, grade, null, from, to, null, null, minutes, fare);
    }

    private TravelTimeInfo ask(String from, String to, String mode) {
        StepListener listener = steps::add;
        return new RouteTool(places, routes, transit).getTravelTime(from, to, mode,
                new ToolContext(Map.of(AiToolSupport.TRACE, trace, AiToolSupport.STEPS, listener)));
    }

    // ---------- 자동차 ----------

    @Test
    void 강릉에서_속초까지_차로는_실제_길찾기_값과_기준_지점을_준다() {
        route("CAR", car(59, 75_712, 3700, 80_200));

        TravelTimeInfo r = ask("강릉", "속초", "CAR");

        assertThat(r.found()).isTrue();
        assertThat(r.from()).isEqualTo("강릉시청 (강원 강릉시)");
        assertThat(r.to()).isEqualTo("속초시청 (강원 속초시)");
        assertThat(r.routes()).containsExactly(new Route("자동차", false, RouteTool.LIVE, 59, "59분", 75.7, 3700, 80_200, null, null, null,
                List.of("동해고속도로 60.1km")));
        assertThat(r.notes()).anyMatch(n -> n.contains("교통 상황 기준")).anyMatch(n -> n.contains("강릉시청")).noneMatch(n -> n.contains("어림"));
        assertThat(trace.last()).satisfies(rec -> {
            assertThat(rec.tool()).isEqualTo("getTravelTime");
            assertThat(rec.success()).isTrue();
            assertThat(rec.summary()).contains("강릉시청", "자동차 59분");
        });
        assertThat(steps).containsExactly("이동 시간을 알아보는 중이에요");
        verifyNoInteractions(transit); // 차만 물었으면 시간표를 찾지 않는다
    }

    @Test
    void 길찾기가_실패하면_한_번_더_묻고_그래도_안_되면_어림값이라고_표시한다() {
        route("CAR", estimated("CAR", 75));

        TravelTimeInfo r = ask("강릉", "속초", "CAR");

        assertThat(r.routes()).singleElement().satisfies(x -> {
            assertThat(x.estimated()).isTrue();
            assertThat(x.source()).isEqualTo(RouteTool.ESTIMATED);
        });
        assertThat(r.notes()).anyMatch(n -> n.contains("직선거리로 어림한 시간") && n.contains("배를 타야 하는 곳이면")).noneMatch(n -> n.contains("교통 상황 기준"));
        assertThat(trace.last().summary()).contains("(어림)");
        verify(routes, times(2)).options(any());
    }

    @Test
    void 길찾기_서비스가_예외를_내면_결과_없이_알린다() {
        when(routes.options(any())).thenThrow(new ExternalApiException("x"));

        TravelTimeInfo r = ask("강릉", "속초", "CAR");

        assertThat(r.found()).isFalse();
        assertThat(r.routes()).isEmpty();
        assertThat(r.notes()).anyMatch(n -> n.contains("자동차 길찾기 결과를 받지 못했어요"));
    }

    // ---------- 도시 안 ----------

    @Test
    void 수단을_말하지_않으면_자동차와_대중교통을_함께_주고_갈아타는_순서를_보여_준다() {
        route("CAR", car(15, 4100, null, 7000));
        route("TRANSIT", new RouteOption("TRANSIT", "지하철", 21, 5000, 1550, null, 1, 9, List.of(
                new RouteStep("WALKING", null, null, null, 4, 300, null),
                new RouteStep("SUBWAY", "4호선", "서울역", "충무로역", 6, 3000, 3),
                new RouteStep("WALKING", null, "충무로역", "충무로역", 2, 0, 1), // 카카오는 갈아타기도 정류장이 있는 걷기로 준다
                new RouteStep("SUBWAY", "3호선", "충무로역", "경복궁역", 7, 3000, 4)), List.of(), false));

        TravelTimeInfo r = ask("서울역", "경복궁", null);

        assertThat(r.routes()).extracting(Route::mode).containsExactly("자동차", "대중교통");
        assertThat(r.routes().get(1)).satisfies(t -> {
            assertThat(t.transitFee()).isEqualTo(1550);
            assertThat(t.tollFee()).isNull();
            assertThat(t.transfers()).isEqualTo(1);
            assertThat(t.walkMinutes()).isEqualTo(9);
            assertThat(t.steps()).containsExactly("걷기 4분", "지하철 4호선 : 서울역 → 충무로역 (6분, 3정거장)", "갈아타기 2분", "지하철 3호선 : 충무로역 → 경복궁역 (7분, 4정거장)");
        });
        verifyNoInteractions(transit);
    }

    @Test
    void 아주_가까우면_걷는_시간도_준다() {
        place("광화문", new Spot("광화문", 37.5759, 126.9769, 1, "서울", "종로구", "서울 종로구", false, null));
        route("CAR", car(5, 900, null, 4800));
        route("TRANSIT", estimated("TRANSIT", 11));
        route("WALK", new RouteOption("WALK", "최단 경로", 8, 600, null, null, null, 8, List.of(), List.of(), false));

        assertThat(ask("경복궁", "광화문", null).routes()).extracting(Route::mode).containsExactly("자동차", "대중교통", "걷기");
    }

    // ---------- 겹치는 이름 ----------

    @Test
    void 이름이_겹치면_계산하지_않고_후보를_준다() {
        when(places.find("고성")).thenReturn(new Found(null, List.of(), List.of("강원 고성군", "경남 고성군"), "'고성' 이름을 쓰는 곳이 여러 곳"));

        TravelTimeInfo r = ask("강릉", "고성", "CAR");

        assertThat(r.found()).isFalse();
        assertThat(r.candidates()).containsExactly("강원 고성군", "경남 고성군");
        assertThat(r.notes()).anyMatch(n -> n.contains("고성"));
        verifyNoInteractions(routes);
    }

    @Test
    void 겹치는_관광지는_첫_결과만_상대_지점_가까이일_때만_정하고_밝힌다() {
        Spot gyeongju = new Spot("불국사", 35.7898, 129.3320, 35, "경북", "경주시", "경북 경주시 불국로 385", false, null);
        Spot gangnam = new Spot("불국사", 37.4776, 127.0750, 1, "서울", "강남구", "서울 강남구 광평로10길 30-71", false, null);
        when(places.find("불국사")).thenReturn(new Found(null, List.of(gyeongju, gangnam), List.of("경북 경주시 불국사", "서울 강남구 불국사"), "여러 곳"));
        place("경주역", new Spot("경주역", 35.7984, 129.1387, 35, "경북", "경주시", "경북 경주시 건천읍", false, null));
        route("CAR", car(35, 25_000, null, 30_000));

        TravelTimeInfo near = ask("경주역", "불국사", "CAR");
        TravelTimeInfo far = ask("서울역", "불국사", "CAR"); // 가까운 강남 불국사로 조용히 정하지 않는다

        assertThat(near.to()).isEqualTo("불국사 (경북 경주시)");
        assertThat(near.notes()).anyMatch(n -> n.contains("경북 경주시 불국사"));
        assertThat(far.found()).isFalse();
        assertThat(far.candidates()).containsExactly("경북 경주시 불국사", "서울 강남구 불국사");
    }

    @Test
    void 장소를_못_찾거나_같은_곳이면_이유를_알린다() {
        when(places.find("없는곳")).thenReturn(Found.missing("'없는곳' 위치를 찾지 못했어요."));

        assertThat(ask("없는곳", "속초", null).notes()).containsExactly("'없는곳' 위치를 찾지 못했어요.");
        assertThat(ask("서울", "서울역", null).notes()).anyMatch(n -> n.contains("같은 곳"));
        verifyNoInteractions(routes);
    }

    // ---------- 도시 사이 대중교통 ----------

    private void trains() {
        when(transit.stations(eq("TRAIN"), eq(1), any(), any(), isNull())).thenReturn(new StationsResponse(
                List.of(new Station("S1", "서울", null, true), new Station("S2", "청량리", null, true), new Station("S3", "용산", null, true)), true));
        when(transit.stations(eq("TRAIN"), eq(6), any(), any(), isNull())).thenReturn(new StationsResponse(
                List.of(new Station("B1", "부산", null, true), new Station("B2", "구포", null, true)), true));
        when(transit.timetable(eq("TRAIN"), eq("S1"), eq("B1"), any(), any(), any())).thenReturn(new TimetableResponse(List.of(
                run("TRAIN", "무궁화호", "서울", "부산", 330, 28_600), run("TRAIN", "KTX", "서울", "부산", 135, 59_800),
                run("TRAIN", "KTX", "서울", "부산", 160, 59_800)), null, true));
        when(transit.timetable(eq("TRAIN"), eq("S3"), eq("B1"), any(), any(), any())).thenReturn(new TimetableResponse(List.of(
                run("TRAIN", "ITX-새마을", "용산", "부산", 290, 42_600)), null, true));
    }

    @Test
    void 도시_사이_대중교통은_가장_빠른_열차와_버스를_주고_어림값은_버린다() {
        route("TRANSIT", estimated("TRANSIT", 700)); // 카카오 NO_RESULTS
        trains();
        when(transit.routes(eq("EXPRESS"), eq(1), eq("서울"), eq("서울"), eq(6), eq("부산"), eq("부산"))).thenReturn(new RoutesResponse(
                List.of(new RoutePair("E1", "서울경부", "E2", "부산", 40)), null, true));
        when(transit.timetable(eq("EXPRESS"), eq("E1"), eq("E2"), any(), any(), any())).thenReturn(new TimetableResponse(List.of(
                run("EXPRESS", "우등", "서울경부", "부산", 255, 41_000), run("EXPRESS", "우등", "서울경부", "부산", 255, 41_000)), "오늘 기준", true));

        TravelTimeInfo r = ask("서울", "부산", "대중교통");

        assertThat(r.found()).isTrue();
        assertThat(r.routes()).isEmpty();
        assertThat(r.rides()).containsExactly(new Ride("열차", "서울", "부산", "KTX", 135, "2시간 15분", "2시간 40분", 59_800, 3),
                new Ride("고속버스", "서울경부", "부산", "우등", 255, "4시간 15분", "4시간 15분", 41_000, 2));
        assertThat(r.notes()).anyMatch(n -> n.contains("시간표 기준") && n.contains("역·터미널까지")).noneMatch(n -> n.contains("어림"));
        verify(transit, never()).timetable(eq("TRAIN"), any(), eq("B2"), any(), any(), any()); // 구포는 큰 역이 아니다
    }

    @Test
    void 역_이름을_말하면_그_역에서_타는_열차만_본다() {
        route("TRANSIT", estimated("TRANSIT", 700));
        trains();

        assertThat(ask("서울역", "부산", "TRANSIT").rides()).singleElement().satisfies(x -> assertThat(x.from()).isEqualTo("서울"));
        verify(transit, never()).timetable(eq("TRAIN"), eq("S3"), any(), any(), any(), any());
    }

    @Test
    void 카카오가_도시_사이_경로를_주면_시간표와_함께_준다() {
        route("TRANSIT", new RouteOption("TRANSIT", "버스", 110, 66_000, 9000, null, 1, 12, List.of(), List.of(), false));

        TravelTimeInfo r = ask("강릉", "속초", "TRANSIT");

        assertThat(r.routes()).singleElement().satisfies(x -> assertThat(x.estimated()).isFalse());
        assertThat(r.notes()).anyMatch(n -> n.contains("시외버스") && n.contains("터미널에서 확인")); // 시외버스를 못 찾으면 더 빠를 수 있다고 알린다
    }

    @Test
    void 열차도_버스도_없으면_시간을_지어내지_않고_모른다고_한다() {
        route("TRANSIT", estimated("TRANSIT", 130));

        TravelTimeInfo r = ask("강릉", "속초", "TRANSIT");

        assertThat(r.found()).isFalse();
        assertThat(r.routes()).isEmpty();
        assertThat(r.rides()).isEmpty();
        assertThat(r.notes()).anyMatch(n -> n.contains("열차는 찾지 못했어요")).anyMatch(n -> n.contains("시간표는 찾지 못했어요"));
    }

    @Test
    void 대표_편은_심야를_뺀_등급과_요금이고_심야뿐이면_심야다() {
        route("TRANSIT", estimated("TRANSIT", 700));
        when(transit.routes(eq("EXPRESS"), any(), any(), any(), any(), any(), any())).thenReturn(new RoutesResponse(
                List.of(new RoutePair("E1", "서울경부", "E2", "부산", 3)), null, true));
        TransitOption night = run("EXPRESS", "심야우등", "서울경부", "부산", 240, 51_900);
        when(transit.timetable(eq("EXPRESS"), any(), any(), any(), any(), any()))
                .thenReturn(new TimetableResponse(List.of(night, run("EXPRESS", "프리미엄", "서울경부", "부산", 250, 52_000),
                        run("EXPRESS", "우등", "서울경부", "부산", 250, 43_300), run("EXPRESS", "우등", "서울경부", "부산", 250, 43_300)), null, true))
                .thenReturn(new TimetableResponse(List.of(night), null, true));

        assertThat(ask("서울", "부산", "BUS").rides()).containsExactly(new Ride("고속버스", "서울경부", "부산", "우등", 250, "4시간 10분", "4시간 10분", 43_300, 4));
        assertThat(ask("서울", "부산", "BUS").rides()).singleElement().satisfies(x -> assertThat(x.grade()).isEqualTo("심야우등"));
        verify(transit, never()).stations(any(), any(), any(), any(), any()); // 버스만 물었으면 열차는 찾지 않는다
    }

    @Test
    void 열차를_받았으면_늦는_버스는_끝까지_기다리지_않고_못_받았다고_한다() {
        route("TRANSIT", estimated("TRANSIT", 700));
        trains();
        when(transit.routes(any(), any(), any(), any(), any(), any(), any())).thenAnswer(i -> {
            Thread.sleep(20_000);
            return null;
        });
        long start = System.nanoTime();

        TravelTimeInfo r = ask("서울", "부산", "TRANSIT");

        assertThat(System.nanoTime() - start).isLessThan(7_000_000_000L);
        assertThat(r.rides()).extracting(Ride::mode).containsExactly("열차");
        assertThat(r.notes()).anyMatch(n -> n.contains("버스가 없다는 뜻은 아니에요"));
    }

    @Test
    void 열차를_하나라도_받았으면_늦는_다른_역도_끝까지_기다리지_않는다() {
        route("TRANSIT", estimated("TRANSIT", 700));
        trains();
        when(transit.timetable(eq("TRAIN"), eq("S3"), any(), any(), any(), any())).thenAnswer(i -> {
            Thread.sleep(20_000);
            return null;
        });
        long start = System.nanoTime();

        assertThat(ask("서울", "부산", "KTX").rides()).singleElement().satisfies(x -> assertThat(x.fastestMinutes()).isEqualTo(135));
        assertThat(System.nanoTime() - start).isLessThan(7_000_000_000L);
    }

    @Test
    void 첫_역의_시간표가_멈춰도_다른_역에서_이미_받은_열차를_버리지_않는다() { // 2026-12-23 실제 호출에서 서울→여수 열차가 통째로 빠졌다
        route("TRANSIT", estimated("TRANSIT", 700));
        trains();
        when(transit.timetable(eq("TRAIN"), eq("S1"), any(), any(), any(), any())).thenAnswer(i -> {
            Thread.sleep(20_000);
            return null;
        });
        long start = System.nanoTime();

        TravelTimeInfo r = ask("서울", "부산", "TRANSIT");

        assertThat(r.rides()).singleElement().satisfies(x -> assertThat(x.from()).isEqualTo("용산"));
        assertThat(System.nanoTime() - start).isLessThan(7_000_000_000L);
    }

    @Test
    void 일부_역의_시간표를_못_받고_나머지가_0편이면_열차가_없다고_하지_않는다() {
        route("TRANSIT", estimated("TRANSIT", 700));
        trains();
        when(transit.timetable(eq("TRAIN"), eq("S1"), any(), any(), any(), any())).thenThrow(new ExternalApiException("x"));
        when(transit.timetable(eq("TRAIN"), eq("S3"), any(), any(), any(), any())).thenReturn(new TimetableResponse(List.of(), "없음", true));

        assertThat(ask("서울", "부산", "KTX").notes()).anyMatch(n -> n.contains("열차가 없다는 뜻은 아니에요")).noneMatch(n -> n.contains("열차는 찾지 못했어요"));
    }

    @Test
    void 시간표_조회가_실패하면_편이_없다고_하지_않는다() {
        route("TRANSIT", estimated("TRANSIT", 700));
        when(transit.stations(eq("TRAIN"), any(), any(), any(), any())).thenThrow(new ExternalApiException("x"));
        when(transit.routes(any(), any(), any(), any(), any(), any(), any())).thenReturn(new RoutesResponse(List.of(), "키 없음", false));

        TravelTimeInfo r = ask("서울", "부산", "TRANSIT");

        assertThat(r.notes()).anyMatch(n -> n.contains("열차가 없다는 뜻은 아니에요"))
                .anyMatch(n -> n.contains("버스가 없다는 뜻은 아니에요")).noneMatch(n -> n.contains("찾지 못했어요"));
    }

    // ---------- 제주·섬 ----------

    private void airports(Map<String, double[]> xy) {
        when(transit.locate(eq("AIR"), any(), any(), any())).thenAnswer(i -> {
            double[] p = xy.get(i.<String>getArgument(1));
            return p == null ? new Located(false, null, null, null) : new Located(true, i.getArgument(1), p[0], p[1]);
        });
        when(transit.stations(eq("AIR"), any(), any(), any(), any())).thenAnswer(i -> new StationsResponse(
                List.of(new Station("ID" + i.getArgument(4), i.getArgument(4) + "국제공항", null, false)), true));
    }

    @Test
    void 제주까지는_차로_묻지_않고_가까운_공항의_비행기_시간을_준다() {
        airports(Map.of("김포", new double[] { 37.5587, 126.8028 }, "청주", new double[] { 36.7220, 127.4959 }, "김해", new double[] { 35.1725, 128.9468 }));
        when(transit.timetable(eq("AIR"), eq("ID김포"), eq("ID제주"), any(), any(), any())).thenReturn(new TimetableResponse(List.of(
                run("AIR", "대한항공", "김포", "제주", 70, null), run("AIR", "제주항공", "김포", "제주", 75, 52_000)), null, true));
        when(transit.timetable(eq("AIR"), eq("ID청주"), eq("ID제주"), any(), any(), any())).thenReturn(new TimetableResponse(List.of(
                run("AIR", "진에어", "청주", "제주", 65, 50_000)), null, true));

        TravelTimeInfo r = ask("서울", "제주", "CAR");

        assertThat(r.found()).isTrue();
        assertThat(r.routes()).isEmpty();
        assertThat(r.rides()).containsExactly(new Ride("비행기", "김포", "제주", "대한항공", 70, "1시간 10분", "1시간 15분", null, 2)); // 더 빠른 청주보다 가까운 김포
        assertThat(r.notes()).anyMatch(n -> n.contains("바다를 건너야")).anyMatch(n -> n.contains("수속"));
        verifyNoInteractions(routes);
    }

    @Test
    void 가까운_공항에_편이_없으면_다음_공항을_본다_제주에서_나올_때도() {
        airports(Map.of("양양", new double[] { 38.0588, 128.6629 }, "원주", new double[] { 37.4592, 127.9771 }));
        when(transit.timetable(eq("AIR"), eq("ID제주"), eq("ID원주"), any(), any(), any())).thenReturn(new TimetableResponse(List.of(
                run("AIR", "진에어", "제주", "원주", 80, null)), null, true));

        TravelTimeInfo r = ask("제주", "강릉", null);

        assertThat(r.rides()).singleElement().satisfies(x -> assertThat(x.to()).isEqualTo("원주"));
    }

    @Test
    void 제주_안에서는_평소처럼_길찾기를_하고_어림값도_표시해_준다() {
        route("CAR", car(65, 50_000, null, 48_000));
        route("TRANSIT", estimated("TRANSIT", 120));

        TravelTimeInfo r = ask("제주", "성산일출봉", null);

        assertThat(r.routes()).extracting(Route::estimated).containsExactly(false, true);
        verifyNoInteractions(transit);
    }

    @Test
    void 배로만_가는_섬은_시간을_지어내지_않는다() {
        TravelTimeInfo r = ask("성산일출봉", "우도봉", "CAR");

        assertThat(r.found()).isFalse();
        assertThat(r.notes()).anyMatch(n -> n.contains("배를 타야"));
        verifyNoInteractions(routes, transit);
    }

    // ---------- 시간 제한 ----------

    @Test
    void 늦거나_실패한_조회는_기다리지_않고_없음으로_본다() {
        long start = System.nanoTime();

        assertThat(Parallel.<String>await(Parallel.start(() -> {
            Thread.sleep(5000);
            return "늦음";
        }), Parallel.deadline(100))).isNull();
        assertThat(Parallel.<String>await(Parallel.start(() -> {
            throw new ExternalApiException("x");
        }), Parallel.deadline(1000))).isNull();
        assertThat(System.nanoTime() - start).isLessThan(2_000_000_000L);
    }

    // ---------- 값 다듬기 ----------

    @ParameterizedTest
    @CsvSource(nullValues = "-", value = { "car, CAR", "자동차, CAR", "KTX, TRAIN", "고속버스, BUS", "transit, TRANSIT", "도보, WALK", "-, -", "비행선, -" })
    void 이동수단_말을_코드로(String text, String expected) {
        assertThat(RouteTool.mode(text)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({ "59, 59분", "60, 1시간", "135, 2시간 15분" })
    void 시간_표시(int minutes, String expected) {
        assertThat(RouteTool.time(minutes)).isEqualTo(expected);
    }
}
