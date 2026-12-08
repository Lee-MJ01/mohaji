package com.ssafy.bu0305.model.service;

import static com.ssafy.bu0305.model.service.PopularRegionService.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.*;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

import com.ssafy.bu0305.model.mapper.RegionInterestMapper;
import com.ssafy.bu0305.model.mapper.RegionInterestMapper.Totals;

class PopularRegionServiceImplTest {
    private final RegionInterestMapper mapper = mock(RegionInterestMapper.class);
    private final PopularRegionService service = new PopularRegionServiceImpl(mapper, mock(PlatformTransactionManager.class));

    @Test
    void 가중합으로_정렬하고_첫_지역과_비교해_점수를_반올림한다() {
        when(mapper.selectTotals(30)).thenReturn(List.of(
                new Totals(1, "서울", 0, 0, 2, 3),
                new Totals(6, "부산", 1, 1, 1, 1),
                new Totals(39, "제주", 0, 0, 5, 0)));

        var actual = service.popular(30, 4);
        assertThat(actual).extracting(Region::sidoCode).containsExactly(6, 1, 39, 32);
        assertThat(actual).extracting(Region::rank).containsExactly(1, 2, 3, 4);
        assertThat(actual).extracting(Region::total).containsExactly(8L, 5L, 5L, 0L);
        assertThat(actual).extracting(Region::score).containsExactly(100, 63, 63, 0);
        assertThat(actual.getFirst().counts()).isEqualTo(new Counts(1, 1, 1, 1));
        assertThat(actual.getLast().sample()).isTrue();
        service.popular(30, 4);
        verify(mapper, times(1)).selectTotals(30);
    }

    @Test
    void 빈_집계는_기본_지역으로_채우고_기간과_개수를_제한한다() {
        var actual = service.popular(1, 100);
        assertThat(actual).extracting(Region::sidoCode).containsExactly(1, 6, 39, 32, 35, 38);
        assertThat(actual).allMatch(row -> row.sample() && row.score() == 0 && row.total() == 0);
        assertThat(service.popular(365, 1)).hasSize(3);
        verify(mapper).selectTotals(7);
        verify(mapper).selectTotals(90);
    }

    @Test
    void 삼십분_안에_같은_사람과_시도와_출처면_한_번만_기록한다() {
        service.record(1, 10, SEARCH, "s:viewer");
        service.record(1, 11, SEARCH, "s:viewer");
        service.record(6, null, SEARCH, "s:viewer");
        service.record(1, 10, VIEW, "s:viewer");
        service.record(1, 10, SEARCH, "m:other");
        service.record(null, null, AI, null);

        verify(mapper, times(2)).insert(1, 10, SEARCH);
        verify(mapper).insert(6, null, SEARCH);
        verify(mapper).insert(1, 10, VIEW);
        verifyNoMoreInteractions(mapper);
    }

    @Test
    void 기록_실패를_호출자에게_던지지_않는다() {
        when(mapper.insert(6, null, AI)).thenThrow(new IllegalStateException("test"));
        assertDoesNotThrow(() -> service.record(6, null, AI, null));
    }
}
