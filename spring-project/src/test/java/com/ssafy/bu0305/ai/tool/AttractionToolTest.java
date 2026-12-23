package com.ssafy.bu0305.ai.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.ssafy.bu0305.ai.resource.dto.AttractionInfo;
import com.ssafy.bu0305.ai.resource.dto.PlaceCheck;
import com.ssafy.bu0305.external.TourOverviewClient;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.PageResponse;
import com.ssafy.bu0305.model.dto.PlaceSearch;
import com.ssafy.bu0305.model.dto.RegionKey;
import com.ssafy.bu0305.model.dto.SearchCondition;
import com.ssafy.bu0305.model.dto.Sido;
import com.ssafy.bu0305.model.service.AttractionService;
import com.ssafy.bu0305.model.service.RegionService;

class AttractionToolTest {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private static Sido sido(int code, String name) {
        Sido s = new Sido();
        s.setSidoCode(code);
        s.setSidoName(name);
        return s;
    }

    private final AttractionService attractionService = mock(AttractionService.class);
    private final TourOverviewClient overviews = mock(TourOverviewClient.class);
    private final AttractionTool tool = new AttractionTool(attractionService, regions(), overviews, Clock.system(SEOUL));

    private static RegionService regions() {
        RegionService regionService = mock(RegionService.class);
        when(regionService.getSidos()).thenReturn(List.of(sido(6, "부산")));
        return regionService;
    }

    private static Attraction place(int no, String title, int typeId, int contentId) {
        Attraction a = attraction(no, title);
        a.setContentTypeId(typeId);
        a.setContentId(contentId);
        a.setAreaCode(6);
        a.setSidoName("부산");
        return a;
    }

    private static Attraction attraction(int no, String title) {
        Attraction a = new Attraction();
        a.setNo(no);
        a.setTitle(title);
        return a;
    }

    @Test
    void searchAttractions_withoutKeyword_usesAiSortAndDeterministicDailySeed() {
        AttractionService attractionService = mock(AttractionService.class);
        RegionService regionService = mock(RegionService.class);
        when(regionService.getSidos()).thenReturn(List.of(sido(6, "부산광역시")));
        when(attractionService.search(any())).thenReturn(new PageResponse<>(List.of(attraction(10, "광안리")), 1, 1, 5));

        Clock day1 = Clock.fixed(Instant.parse("2026-12-08T03:00:00Z"), SEOUL);
        AttractionTool tool = new AttractionTool(attractionService, regionService, day1);

        var r1 = tool.searchAttractions("부산", null, "관광지", null);
        var r2 = tool.searchAttractions("부산", null, "관광지", null);

        assertThat(r1).isEqualTo(r2);
        ArgumentCaptor<SearchCondition> captor = ArgumentCaptor.forClass(SearchCondition.class);
        verify(attractionService, times(2)).search(captor.capture());
        List<SearchCondition> conds = captor.getAllValues();
        assertThat(conds.get(0).getSort()).isEqualTo(SearchCondition.SORT_AI);
        assertThat(conds.get(0).getSeed()).isNotNull().isEqualTo(conds.get(1).getSeed());

        Clock day2 = Clock.fixed(Instant.parse("2026-12-09T03:00:00Z"), SEOUL);
        AttractionTool nextDayTool = new AttractionTool(attractionService, regionService, day2);
        assertThat(nextDayTool.dailySeed(6, 12)).isNotEqualTo(tool.dailySeed(6, 12));
    }

    @Test
    void 낱말로_찾으면_한_번에_이름을_넘기고_인기순_검색은_하지_않는다() {
        when(attractionService.searchPlaces(any())).thenReturn(List.of(place(20, "해운대해수욕장", 12, 126081)));

        tool.searchAttractions("부산", "해운대", null, null);

        ArgumentCaptor<PlaceSearch> captor = ArgumentCaptor.forClass(PlaceSearch.class);
        verify(attractionService, times(1)).searchPlaces(captor.capture());
        verify(attractionService, never()).search(any());
        assertThat(captor.getValue().getWords()).containsExactly(List.of("해운대"));
        assertThat(captor.getValue().getPhrase()).isEqualTo("해운대");
        assertThat(captor.getValue().getAreas()).containsExactly(new RegionKey(6, null));
    }

    @Test
    void 이름을_말한_검색만_앞의_세_곳에_설명을_받아_채운다() {
        when(attractionService.searchPlaces(any())).thenReturn(List.of(place(1, "해운대 가", 12, 11), place(2, "해운대 나", 12, 12),
                place(3, "해운대 다", 12, 13), place(4, "해운대 라", 12, 14)));
        when(overviews.fetchAll(List.of(11, 12, 13))).thenReturn(Map.of(11, "모래가 고운 바닷가"));

        assertThat(tool.searchAttractions("부산", "해운대", null, null)).extracting(AttractionInfo::overview)
                .containsExactly("모래가 고운 바닷가", null, null, null);

        clearInvocations(overviews);
        tool.searchAttractions("부산", "바다", null, null);
        verify(overviews, never()).fetchAll(any());
    }

    @Test
    void 이름_확인은_한_번_조회하고_설명이_없는_곳만_받아_온다() {
        Attraction known = place(1, "광안리해수욕장", 12, 126078);
        known.setOverview("이미 있는<br>설명");
        when(attractionService.findByNames(any(), any())).thenReturn(List.of(known, place(2, "태종대 (부산 국가지질공원)", 12, 126658)));
        when(overviews.fetchAll(List.of(126658))).thenReturn(Map.of(126658, "바위 절벽"));

        PlaceCheck result = tool.checkPlaces(List.of("광안리 해변", "태종대", "없는 곳", " "), "부산", null);

        verify(attractionService, times(1)).findByNames(eq(List.of(6)), any());
        assertThat(result.found()).extracting(AttractionInfo::title, AttractionInfo::overview)
                .containsExactly(tuple("광안리해수욕장", "이미 있는 설명"), tuple("태종대 (부산 국가지질공원)", "바위 절벽"));
        assertThat(result.notFound()).containsExactly("없는 곳");
    }

    @Test
    void 이름을_넘기지_않아도_이름_확인은_빈_결과다() {
        assertThat(tool.checkPlaces(null, null, null)).isEqualTo(new PlaceCheck(List.of(), List.of()));
    }
}
