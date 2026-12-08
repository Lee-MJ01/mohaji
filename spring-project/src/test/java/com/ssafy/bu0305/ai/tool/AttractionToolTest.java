package com.ssafy.bu0305.ai.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.PageResponse;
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
    void searchAttractions_withKeyword_keepsDefaultSort() {
        AttractionService attractionService = mock(AttractionService.class);
        RegionService regionService = mock(RegionService.class);
        when(regionService.getSidos()).thenReturn(List.of(sido(6, "부산광역시")));
        when(attractionService.search(any())).thenReturn(new PageResponse<>(List.of(attraction(20, "해운대")), 1, 1, 5));

        Clock day1 = Clock.fixed(Instant.parse("2026-12-08T03:00:00Z"), SEOUL);
        AttractionTool tool = new AttractionTool(attractionService, regionService, day1);

        tool.searchAttractions("부산", "해운대", null, null);

        ArgumentCaptor<SearchCondition> captor = ArgumentCaptor.forClass(SearchCondition.class);
        verify(attractionService).search(captor.capture());
        assertThat(captor.getValue().getSort()).isNull();
        assertThat(captor.getValue().getSeed()).isNull();
        assertThat(captor.getValue().getKeyword()).isEqualTo("해운대");
    }
}
