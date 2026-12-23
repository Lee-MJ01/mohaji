package com.ssafy.bu0305.ai.itinerary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.ai.itinerary.ItineraryDraft.Move;
import com.ssafy.bu0305.ai.itinerary.RegionScope.Kind;
import com.ssafy.bu0305.ai.tool.IntercityRides;
import com.ssafy.bu0305.ai.tool.IntercityRides.Run;
import com.ssafy.bu0305.model.dto.RouteDtos.OptionsResponse;
import com.ssafy.bu0305.model.dto.RouteDtos.RouteOption;
import com.ssafy.bu0305.model.dto.TransitDtos.TransitOption;
import com.ssafy.bu0305.model.mapper.AttractionMapper;
import com.ssafy.bu0305.model.service.RouteService;

/** U3 CityTransit 이동편 선택·참고 시간표·어림·제주 비행기·자동차·시간 초과 테스트 */
class CityTransitTest {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 1);
    private static final LocalDate TRIP_DATE = LocalDate.of(2026, 12, 20);
    private static final RegionScope SEOUL_SCOPE = new RegionScope(1, null, "서울", Kind.METRO_CITY);
    private static final RegionScope BUSAN_SCOPE = new RegionScope(6, null, "부산", Kind.METRO_CITY);
    private static final RegionScope JEJU_SCOPE = new RegionScope(39, null, "제주특별자치도", Kind.PROVINCE);

    IntercityRides intercity;
    RouteService routeService;
    AttractionMapper attractionMapper;
    Clock clock;
    CityTransit transit;

    @BeforeEach
    void setUp() {
        intercity = mock(IntercityRides.class);
        routeService = mock(RouteService.class);
        attractionMapper = mock(AttractionMapper.class);
        clock = Clock.fixed(TODAY.atTime(9, 0).atZone(SEOUL).toInstant(), SEOUL);
        transit = new CityTransit(intercity, routeService, attractionMapper, clock, Runnable::run,
                Duration.ofSeconds(5));
    }

    private static Run run(String mode, String carrier, String dep, String arr, int minutes, int fare,
            boolean reference) {
        LocalDateTime depDt = LocalDateTime.parse("2026-12-20T" + dep + ":00");
        LocalDateTime arrDt = LocalDateTime.parse("2026-12-20T" + arr + ":00");
        TransitOption opt = new TransitOption(mode, carrier, "001", "출발지", "도착지", depDt, arrDt, minutes, fare);
        return new Run(mode, "DEP1", "ARR1", opt, reference);
    }

    @Test
    void 여덟시에서_열시반_사이_도착이_가장_빠른_편을_고른다() {
        List<Run> runs = List.of(
                run("TRAIN", "무궁화호", "08:00", "13:20", 320, 28600, false),
                run("TRAIN", "KTX", "08:30", "11:10", 160, 59800, false),
                run("TRAIN", "KTX", "08:40", "11:10", 150, 59800, false),
                run("TRAIN", "KTX", "07:00", "09:40", 160, 59800, false));
        when(intercity.trainRuns(any(), any(), eq(TRIP_DATE), anyLong(), anyLong())).thenReturn(runs);

        Move m = transit.find(2, SEOUL_SCOPE, BUSAN_SCOPE, TRIP_DATE, "TRANSIT", null);

        assertThat(m.estimated()).isFalse();
        assertThat(m.reference()).isFalse();
        assertThat(m.mode()).isEqualTo("TRAIN");
        assertThat(m.depTime()).isEqualTo("08:40");
        assertThat(m.arrTime()).isEqualTo("11:10");
        assertThat(m.minutes()).isEqualTo(150);
        assertThat(m.openFrom()).isEqualTo(11 * 60 + 40); // 11:10 + 30분
    }

    @Test
    void 심야_편은_제외한다() {
        List<Run> runs = List.of(
                run("EXPRESS", "심야우등", "08:10", "12:00", 230, 35000, false),
                run("EXPRESS", "우등고속", "09:00", "13:10", 250, 32000, false));
        when(intercity.busRuns(any(), any(), eq(TRIP_DATE))).thenReturn(runs);

        Move m = transit.find(2, SEOUL_SCOPE, BUSAN_SCOPE, TRIP_DATE, "TRANSIT", "버스로 가고 싶어");

        assertThat(m.mode()).isEqualTo("EXPRESS");
        assertThat(m.carrier()).isEqualTo("우등고속");
        assertThat(m.depTime()).isEqualTo("09:00");
    }

    @Test
    void 날짜가_없거나_해당일_시간표가_없으면_오늘_참고_시간표를_쓴다() {
        Run todayRun = run("TRAIN", "KTX", "08:00", "10:40", 160, 59800, false);
        when(intercity.trainRuns(any(), any(), eq(TODAY), anyLong(), anyLong())).thenReturn(List.of(todayRun));
        when(intercity.trainRuns(any(), any(), eq(TRIP_DATE), anyLong(), anyLong())).thenReturn(List.of());

        Move undated = transit.find(2, SEOUL_SCOPE, BUSAN_SCOPE, null, "TRANSIT", null);
        assertThat(undated.reference()).isTrue();
        assertThat(undated.estimated()).isFalse();

        Move fallback = transit.find(2, SEOUL_SCOPE, BUSAN_SCOPE, TRIP_DATE, "TRANSIT", null);
        assertThat(fallback.reference()).isTrue();
        assertThat(fallback.estimated()).isFalse();
    }

    @Test
    void 시간표를_전혀_못_받으면_어림값으로_내고_시각과_역은_지어내지_않는다() {
        when(intercity.trainRuns(any(), any(), any(), anyLong(), anyLong())).thenThrow(new RuntimeException("no key"));
        when(intercity.busRuns(any(), any(), any())).thenThrow(new RuntimeException("no key"));

        Move m = transit.find(2, SEOUL_SCOPE, BUSAN_SCOPE, TRIP_DATE, "TRANSIT", null);

        assertThat(m.estimated()).isTrue();
        assertThat(m.mode()).isEqualTo("TRANSIT");
        assertThat(m.carrier()).isNull();
        assertThat(m.depName()).isNull();
        assertThat(m.arrName()).isNull();
        assertThat(m.depTime()).isNull();
        assertThat(m.arrTime()).isNull();
        assertThat(m.minutes()).isPositive().satisfies(min -> assertThat(min % 5).isZero());
        // D4: 출발 09:00 기준 + minutes + 어림 여유 30분
        assertThat(m.openFrom()).isEqualTo(((9 * 60 + m.minutes() + 30 + 4) / 5) * 5);
    }

    @Test
    void 제주가_끼면_자동차라도_항상_비행기로_찾는다() {
        Run flight = run("AIR", "대한항공", "08:30", "09:40", 70, 82000, false);
        when(intercity.flightRuns(any(), eq(true), eq(TRIP_DATE), anyLong())).thenReturn(List.of(flight));

        Move m = transit.find(2, BUSAN_SCOPE, JEJU_SCOPE, TRIP_DATE, "CAR", "차로 갈래");

        assertThat(m.mode()).isEqualTo("AIR");
        assertThat(m.estimated()).isFalse();
        assertThat(m.openFrom()).isEqualTo(10 * 60 + 40); // 09:40 + 비행기 여유 60분

        when(intercity.flightRuns(any(), anyBoolean(), any(), anyLong())).thenReturn(List.of());
        Move est = transit.find(2, BUSAN_SCOPE, JEJU_SCOPE, TRIP_DATE, "CAR", null);
        assertThat(est.mode()).isEqualTo("AIR");
        assertThat(est.estimated()).isTrue();
        assertThat(est.minutes()).isEqualTo(70);
    }

    @Test
    void 자동차는_RouteService_결과로_09시_출발하며_여유는_0분이다() {
        RouteOption car = new RouteOption("CAR", "추천", 270, 390000, 21000, null, null, null, List.of(), List.of(),
                false);
        when(routeService.options(any())).thenReturn(new OptionsResponse(List.of(car), true));

        Move m = transit.find(2, SEOUL_SCOPE, BUSAN_SCOPE, TRIP_DATE, "CAR", null);

        assertThat(m.mode()).isEqualTo("CAR");
        assertThat(m.estimated()).isFalse();
        assertThat(m.depTime()).isEqualTo("09:00");
        assertThat(m.arrTime()).isEqualTo("13:30");
        assertThat(m.minutes()).isEqualTo(270);
        assertThat(m.openFrom()).isEqualTo(13 * 60 + 30);
    }

    @Test
    void 시간_초과면_예외_없이_어림값으로_돌려준다() {
        ExecutorService pool = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "test-timeout");
            t.setDaemon(true);
            return t;
        });
        try {
            CityTransit shortTimeout = new CityTransit(intercity, routeService, attractionMapper, clock, pool,
                    Duration.ofMillis(80));
            when(intercity.trainRuns(any(), any(), any(), anyLong(), anyLong())).thenAnswer(inv -> {
                Thread.sleep(500);
                return List.of();
            });

            Move m = shortTimeout.find(2, SEOUL_SCOPE, BUSAN_SCOPE, TRIP_DATE, "TRANSIT", null);

            assertThat(m.estimated()).isTrue();
            assertThat(m.mode()).isEqualTo("TRANSIT");
            assertThat(m.minutes()).isPositive();
        } finally {
            pool.shutdownNow();
        }
    }
}
