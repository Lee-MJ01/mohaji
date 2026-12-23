package com.ssafy.bu0305.ai.itinerary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.ai.itinerary.NormalizeResult.Ok;
import com.ssafy.bu0305.ai.itinerary.NormalizeResult.Rejected;
import com.ssafy.bu0305.model.dto.Gugun;
import com.ssafy.bu0305.model.dto.Sido;
import com.ssafy.bu0305.model.mapper.RegionMapper;

import tools.jackson.databind.json.JsonMapper;

/** U2 여러 도시 요청 정리 + D6 옛 초안 JSON 읽기 테스트 */
class MultiCityNormalizerTest {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private RequestNormalizer normalizer;

    @BeforeEach
    void setUp() {
        RegionMapper mapper = mock(RegionMapper.class);
        when(mapper.selectSidos()).thenReturn(List.of(
                sido(1, "서울"), sido(6, "부산"), sido(37, "전북특별자치도"),
                sido(38, "전라남도"), sido(39, "제주특별자치도"), sido(32, "강원특별자치도"), sido(36, "경상남도")));
        when(mapper.selectGuguns(anyInt())).thenReturn(List.of());
        when(mapper.selectGuguns(6)).thenReturn(List.of(gugun(6, 1, "강서구"), gugun(6, 2, "해운대구")));
        when(mapper.selectGuguns(37)).thenReturn(List.of(gugun(37, 1, "전주시")));
        when(mapper.selectGuguns(38)).thenReturn(List.of(gugun(38, 1, "여수시")));
        when(mapper.selectAllGuguns()).thenReturn(List.of(
                gugun(6, 1, "강서구"), gugun(6, 2, "해운대구"),
                gugun(37, 1, "전주시"), gugun(38, 1, "여수시"),
                gugun(32, 1, "고성군"), gugun(36, 1, "고성군")));
        Clock clock = Clock.fixed(LocalDate.of(2026, 12, 1).atStartOfDay(SEOUL).toInstant(), SEOUL);
        normalizer = new RequestNormalizer(mapper, clock);
    }

    private static Sido sido(int code, String name) {
        Sido s = new Sido();
        s.setSidoCode(code);
        s.setSidoName(name);
        return s;
    }

    private static Gugun gugun(int sido, int code, String name) {
        Gugun g = new Gugun();
        g.setSidoCode(sido);
        g.setGugunCode(code);
        g.setGugunName(name);
        return g;
    }

    private static ItineraryRequest req(String region, Integer nights, List<String> dayRegions) {
        return new ItineraryRequest(region, null, null, 2, null, "보통", null, null, null, nights, null, null, null, null,
                dayRegions);
    }

    @Test
    void dayRegions_서울_부산_서울_정리하고_기간가정은_붙이지_않는다() {
        NormalizeResult r = normalizer.normalize(req(null, null, List.of("서울", "부산", "서울")));
        assertThat(r).isInstanceOf(Ok.class);
        NormalizedRequest n = ((Ok) r).request();

        assertThat(n.multiCity()).isTrue();
        assertThat(n.dayRegions()).extracting(RegionScope::name).containsExactly("서울", "부산", "서울");
        assertThat(n.region().name()).isEqualTo("서울");
        assertThat(n.end()).isEqualTo(n.start().plusDays(2));
        assertThat(n.assumptions()).noneMatch(a -> a.contains("기간을 몰라") || a.contains("당일"));
    }

    @Test
    void region_서울_부산_3일은_앞도시부터_하루씩_나눈다() {
        NormalizeResult r = normalizer.normalize(req("서울, 부산", 2, null));
        assertThat(r).isInstanceOf(Ok.class);
        NormalizedRequest n = ((Ok) r).request();

        assertThat(n.multiCity()).isTrue();
        assertThat(n.dayRegions()).extracting(RegionScope::name).containsExactly("서울", "서울", "부산");
    }

    @Test
    void 시도_없는_전국_유일_구군_전주_여수를_여러_도시로_읽는다() {
        NormalizeResult r = normalizer.normalize(req("전주, 여수", null, null));
        assertThat(r).isInstanceOf(Ok.class);
        NormalizedRequest n = ((Ok) r).request();

        assertThat(n.multiCity()).isTrue();
        assertThat(n.dayRegions()).extracting(RegionScope::sidoCode).containsExactly(37, 38);
        assertThat(n.dayRegions()).extracting(RegionScope::name).containsExactly("전북특별자치도 전주시", "전라남도 여수시");
    }

    @Test
    void 겹치는_구군_고성은_받지_않는다() {
        NormalizeResult r = normalizer.normalize(req(null, null, List.of("서울", "고성")));
        assertThat(r).isInstanceOf(Rejected.class);
        assertThat(((Rejected) r).message()).contains("고성");
    }

    @Test
    void 부산1박_제주1박_dayRegions_3일을_그대로_정리한다() {
        NormalizeResult r = normalizer.normalize(req(null, null, List.of("부산", "제주", "제주")));
        assertThat(r).isInstanceOf(Ok.class);
        NormalizedRequest n = ((Ok) r).request();

        assertThat(n.multiCity()).isTrue();
        assertThat(n.dayRegions()).extracting(RegionScope::sidoCode).containsExactly(6, 39, 39);
        assertThat(n.end()).isEqualTo(n.start().plusDays(2));
    }

    @Test
    void 도시수보다_일수가_적으면_거절한다() {
        NormalizeResult r = normalizer.normalize(req("서울, 부산, 제주", 1, null));
        assertThat(r).isInstanceOf(Rejected.class);
        assertThat(((Rejected) r).message()).contains("도시 3곳을 돌려면 3일은 필요해요");
    }

    @Test
    void 한_시도_두_구군은_기존_단일_범위로_유지한다() {
        NormalizeResult r = normalizer.normalize(req(null, 1, List.of("부산 해운대구", "부산 강서구")));
        assertThat(r).isInstanceOf(Ok.class);
        NormalizedRequest n = ((Ok) r).request();

        assertThat(n.multiCity()).isFalse();
        assertThat(n.dayRegions()).isEmpty();
        assertThat(n.region().sidoCode()).isEqualTo(6);
        assertThat(n.region().gugunCodes()).containsExactly(2, 1);
    }

    @Test
    void 출발지만_붙은_여행은_한_도시로_정리한다() {
        NormalizeResult r = normalizer.normalize(req("서울에서 출발해 부산", 2, null));
        assertThat(r).isInstanceOf(Ok.class);
        NormalizedRequest n = ((Ok) r).request();

        assertThat(n.multiCity()).isFalse();
        assertThat(n.region().sidoCode()).isEqualTo(6);
        assertThat(n.region().name()).isEqualTo("부산");
    }

    @Test
    void 옛_초안_JSON_새_칸이_없어도_읽힌다() {
        String legacyJson = """
                {
                  "draftId": "legacy-1",
                  "conversationId": "c1",
                  "title": "부산 1박 2일",
                  "region": {"sidoCode": 6, "gugunCode": 2, "name": "부산 해운대구"},
                  "startDate": "2026-12-20",
                  "endDate": "2026-12-21",
                  "people": 2,
                  "assumptions": [],
                  "mode": "AI",
                  "days": [
                    {
                      "dayNo": 1,
                      "date": "2026-12-20",
                      "weather": null,
                      "items": [
                        {
                          "seq": 1,
                          "attractionNo": 100,
                          "name": "해운대",
                          "contentType": "관광지",
                          "time": "10:00",
                          "stayMin": 90,
                          "reason": "좋아요",
                          "indoorAlt": null,
                          "lat": 35.1587,
                          "lng": 129.1604,
                          "fixedTime": false
                        }
                      ]
                    }
                  ],
                  "issues": [],
                  "warnings": [],
                  "createdAt": "2026-12-01T10:00:00",
                  "undated": false
                }
                """;
        JsonMapper json = JsonMapper.builder().findAndAddModules().build();
        ItineraryDraft draft = json.readValue(legacyJson, ItineraryDraft.class);

        assertThat(draft.draftId()).isEqualTo("legacy-1");
        assertThat(draft.dayRegions()).isNull();
        assertThat(draft.moves()).isNull();
        assertThat(draft.multiCity()).isFalse();
        assertThat(draft.days()).hasSize(1);
    }
}
