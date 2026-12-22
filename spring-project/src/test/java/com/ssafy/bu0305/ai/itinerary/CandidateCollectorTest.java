package com.ssafy.bu0305.ai.itinerary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.ai.itinerary.RegionScope.Kind;
import com.ssafy.bu0305.model.dto.DailyWeather;
import com.ssafy.bu0305.model.dto.WeatherResponse;
import com.ssafy.bu0305.model.mapper.AttractionMapper;
import com.ssafy.bu0305.model.mapper.BoardMapper;
import com.ssafy.bu0305.model.mapper.HotplaceMapper;
import com.ssafy.bu0305.model.mapper.NewsMapper;
import com.ssafy.bu0305.model.service.WeatherService;

/**
 * 같은 스레드 실행기를 넣어 트랜잭션 안에서 넣은 테스트 데이터가 조회에 보이게 한다.
 * (운영에서는 병렬 실행기를 쓴다)
 */
@SpringBootTest(properties = "enjoytrip.news.auto-crawl=false")
@Transactional
class CandidateCollectorTest {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 30);
    private static final RegionScope BUSAN = new RegionScope(6, null, "부산", Kind.METRO_CITY);

    @Autowired
    AttractionMapper attractionMapper;
    @Autowired
    HotplaceMapper hotplaceMapper;
    @Autowired
    BoardMapper boardMapper;
    @Autowired
    NewsMapper newsMapper;
    @Autowired
    JdbcTemplate jdbc;

    WeatherService weather;
    CandidateCollector collector;

    @BeforeEach
    void setUp() {
        weather = mock(WeatherService.class);
        Clock clock = Clock.fixed(TODAY.atStartOfDay(SEOUL).toInstant(), SEOUL);
        collector = new CandidateCollector(attractionMapper, hotplaceMapper, boardMapper, newsMapper, weather, clock,
                Runnable::run, Duration.ofSeconds(8));
    }

    private NormalizedRequest req(LocalDate start) {
        return new NormalizedRequest(BUSAN, start, start.plusDays(1), 2, null, null, List.of(), null, null, List.of(), false);
    }

    private NormalizedRequest reqWithPlaces(List<String> places) {
        LocalDate start = TODAY.plusDays(10);
        return new NormalizedRequest(BUSAN, start, start.plusDays(1), 2, null, null, List.of(), null, null, places, false);
    }

    private WeatherResponse forecast() {
        List<DailyWeather> days = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            days.add(new DailyWeather(TODAY.plusDays(i), 1, 8, 10, "01d", "맑음"));
        }
        return WeatherResponse.of(days);
    }

    @Test
    void busan_returnsUpTo40_mixedTypes() {
        when(weather.forecast(anyDouble(), anyDouble())).thenReturn(forecast());

        CandidatePool pool = collector.collect(req(TODAY.plusDays(1)), List.of(), s -> {
        });

        assertThat(pool.attractions()).isNotEmpty().hasSizeLessThanOrEqualTo(40);
        assertThat(pool.attractions()).anyMatch(c -> c.contentTypeId() == 39);
        assertThat(pool.attractions()).allMatch(c -> attractionMapper.selectByNo(c.attractionNo()).getAreaCode() == 6);
        assertThat(pool.weather()).containsKey(TODAY.plusDays(1));
        assertThat(pool.weather().get(TODAY.plusDays(1)).icon()).isEqualTo("01d");
    }

    @Test
    void hasPosition_rejectsMissingAndOutsideKorea() {
        assertThat(CandidateCollector.hasPosition(at(35.1587, 129.1604))).isTrue();
        assertThat(CandidateCollector.hasPosition(at(33.1180, 126.2670))).isTrue(); // 마라도
        assertThat(CandidateCollector.hasPosition(at(37.2410, 131.8650))).isTrue(); // 독도
        assertThat(CandidateCollector.hasPosition(at(19.69442748, 117.9925662504))).isFalse();
        assertThat(CandidateCollector.hasPosition(at(null, 129.1604))).isFalse();
    }

    private static com.ssafy.bu0305.model.dto.Attraction at(Double lat, Double lng) {
        var a = new com.ssafy.bu0305.model.dto.Attraction();
        a.setLatitude(lat);
        a.setLongitude(lng);
        return a;
    }

    @Test
    void undated_skipsWeatherButStillCollectsCandidates() {
        NormalizedRequest undated = new NormalizedRequest(BUSAN, TODAY, TODAY.plusDays(1), 2, null, null,
                List.of(), null, null, List.of(), true);
        CandidatePool pool = collector.collect(undated, List.of(), s -> {});

        assertThat(pool.attractions()).isNotEmpty();
        assertThat(pool.weather()).isEmpty();
        verify(weather, never()).forecast(anyDouble(), anyDouble());
    }

    @Test
    void seasideTheme_collectsBeachesBeforeGeneralCandidates() {
        LocalDate start = TODAY.plusDays(30);
        NormalizedRequest beach = new NormalizedRequest(BUSAN, start, start, 2, null, "바다 위주",
                List.of(), null, null, List.of(), true);
        CandidatePool pool = collector.collect(beach, List.of(), s -> {});

        assertThat(pool.attractions()).anyMatch(c -> c.name().contains("해수욕장"));
        assertThat(ItineraryTheme.from(beach.style()).matches(pool.attractions().getFirst())).isTrue();
        assertThat(pool.attractions()).anyMatch(c -> c.contentTypeId() == 39);
    }

    @Test
    void nearbyRestaurants_areOrderedByDistanceInRequestedArea() {
        double lat = 35.1587;
        double lng = 129.1604;
        var rows = attractionMapper.selectNearbyRestaurants(6, null, lat, lng, .12, 10);
        assertThat(rows).hasSize(10).allMatch(a -> a.getContentTypeId() == 39 && a.getAreaCode() == 6);
        assertThat(rows.stream().map(a -> Math.pow(a.getLatitude() - lat, 2) + Math.pow(a.getLongitude() - lng, 2)))
                .isSorted();
    }

    @Test
    void requestedPlace_isFirstCandidate() {
        CandidatePool pool = collector.collect(reqWithPlaces(List.of("감천문화마을")), List.of(), s -> {
        });

        assertThat(pool.attractions().get(0).attractionNo()).isEqualTo(58727);
        assertThat(pool.attractions().get(0).name()).contains("감천문화마을");
        assertThat(pool.attractions()).extracting(CandidatePool.Candidate::attractionNo).doesNotHaveDuplicates();
        assertThat(pool.notes()).noneMatch(n -> n.contains("찾지 못했어요"));
    }

    @Test
    void requestedPlace_notFound_addsNote() {
        CandidatePool pool = collector.collect(reqWithPlaces(List.of("없는장소이름123", "감천문화마을")), List.of(), s -> {
        });

        assertThat(pool.notes()).contains("'없는장소이름123'은(는) 여행지 자료에서 찾지 못했어요");
        assertThat(pool.attractions().get(0).attractionNo()).isEqualTo(58727);
    }

    /** 부산에서 좌표가 있는 관광지 번호 (큰 번호부터 n개) */
    private List<Integer> busanNos(int n) {
        return jdbc.queryForList("SELECT no FROM attractions WHERE area_code = 6 AND latitude IS NOT NULL "
                + "AND content_type_id IN (12, 14, 39) ORDER BY no DESC LIMIT " + n, Integer.class);
    }

    @Test
    void baseDraftPlaces_comeAfterRequestedPlaces_beforeDefaults() {
        List<Integer> base = busanNos(5).stream().filter(n -> n != 58727).toList();

        CandidatePool pool = collector.collect(reqWithPlaces(List.of("감천문화마을")), base, s -> {
        });

        List<Integer> nos = pool.attractions().stream().map(CandidatePool.Candidate::attractionNo).toList();
        assertThat(nos.get(0)).isEqualTo(58727);
        assertThat(nos.subList(1, 1 + base.size())).containsExactlyElementsOf(base);
        assertThat(nos).doesNotHaveDuplicates();
    }

    @Test
    void duplicatesBetweenPlacesAndBase_removed() {
        CandidatePool pool = collector.collect(reqWithPlaces(List.of("감천문화마을")), List.of(58727, 58727), s -> {
        });

        assertThat(pool.attractions().stream().filter(c -> c.attractionNo() == 58727)).hasSize(1);
    }

    @Test
    void totalCappedAt60_withPlacesAndBase() {
        CandidatePool pool = collector.collect(reqWithPlaces(List.of("감천문화마을")), busanNos(80), s -> {
        });

        assertThat(pool.attractions()).hasSize(60);
        assertThat(pool.attractions().get(0).attractionNo()).isEqualTo(58727);
    }

    @Test
    void defaults_sameRequest_sameCandidates() {
        List<Integer> a = collector.collect(req(TODAY.plusDays(10)), List.of(), s -> {
        }).attractions().stream().map(CandidatePool.Candidate::attractionNo).toList();
        List<Integer> b = collector.collect(req(TODAY.plusDays(10)), List.of(), s -> {
        }).attractions().stream().map(CandidatePool.Candidate::attractionNo).toList();

        assertThat(a).isNotEmpty().isEqualTo(b);
    }

    @Test
    void defaults_notJustAlphabeticalFirst_spreadAcrossGuguns() {
        CandidatePool pool = collector.collect(req(TODAY.plusDays(10)), List.of(), s -> {
        });

        assertThat(pool.attractions().stream().map(CandidatePool.Candidate::gugunCode).distinct().count())
                .isGreaterThanOrEqualTo(5);
    }

    @Test
    void weatherOnlyWithin5Days() {
        CandidatePool pool = collector.collect(req(TODAY.plusDays(10)), List.of(), s -> {
        });

        assertThat(pool.weather()).isEmpty();
        verify(weather, never()).forecast(anyDouble(), anyDouble());
    }

    @Test
    void newsLast14DaysOnly() {
        // 실제 부산 기사가 10건 상한을 채워 결과가 흔들리지 않도록, 이 트랜잭션 안에서만 비운다 (롤백됨)
        jdbc.update("DELETE FROM news WHERE sido_code = 6");
        insertNews("old", TODAY.minusDays(15).atTime(12, 0));
        insertNews("edge", TODAY.minusDays(13).atTime(12, 0));
        insertNews("fresh", TODAY.minusDays(3).atTime(12, 0));

        CandidatePool pool = collector.collect(req(TODAY.plusDays(10)), List.of(), s -> {
        });

        assertThat(pool.news()).extracting(n -> n.getLink())
                .containsExactly("https://test.example/fresh", "https://test.example/edge");
    }

    @Test
    void slowSource_timesOut_othersStillReturned() {
        when(weather.forecast(anyDouble(), anyDouble())).thenAnswer(inv -> {
            Thread.sleep(3000);
            return forecast();
        });
        ExecutorService threads = Executors.newFixedThreadPool(5);
        try {
            CandidateCollector slow = new CandidateCollector(attractionMapper, hotplaceMapper, boardMapper,
                    newsMapper, weather, Clock.fixed(TODAY.atStartOfDay(SEOUL).toInstant(), SEOUL), threads,
                    Duration.ofSeconds(1));
            long t0 = System.nanoTime();
            CandidatePool result = slow.collect(req(TODAY.plusDays(1)), List.of(), s -> {
            });
            long ms = (System.nanoTime() - t0) / 1_000_000;

            assertThat(ms).isLessThan(2500);
            assertThat(result.attractions()).isNotEmpty();
            assertThat(result.weather()).isEmpty();
            assertThat(result.notes()).anyMatch(n -> n.contains("날씨"));
        } finally {
            threads.shutdownNow();
        }
    }

    @Test
    void oneSourceFails_othersStillReturned() {
        when(weather.forecast(anyDouble(), anyDouble())).thenThrow(new RuntimeException("boom"));

        CandidatePool pool = collector.collect(req(TODAY.plusDays(1)), List.of(), s -> {
        });

        assertThat(pool.attractions()).isNotEmpty();
        assertThat(pool.weather()).isEmpty();
        assertThat(pool.notes()).anyMatch(n -> n.contains("날씨"));
    }

    @Test
    void stepsEmitted() {
        when(weather.forecast(anyDouble(), anyDouble())).thenReturn(forecast());
        List<String> steps = new ArrayList<>();

        collector.collect(req(TODAY.plusDays(1)), List.of(), steps::add);

        assertThat(steps).anyMatch(s -> s.contains("여행지"));
        assertThat(steps).anyMatch(s -> s.contains("뉴스"));
        assertThat(steps).anyMatch(s -> s.contains("날씨"));
    }

    private void insertNews(String slug, java.time.LocalDateTime publishedAt) {
        jdbc.update("INSERT INTO news (title, link, link_hash, source, keyword, sido_code, published_at) "
                + "VALUES (?, ?, ?, 'test', '부산', 6, ?)", "title " + slug, "https://test.example/" + slug,
                ("hash-" + slug + "-" + System.nanoTime()), publishedAt);
    }
}
