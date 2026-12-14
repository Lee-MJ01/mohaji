package com.ssafy.bu0305.model.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.MapPoint;
import com.ssafy.bu0305.model.dto.MapPointsResult;
import com.ssafy.bu0305.model.dto.SearchCondition;
import com.ssafy.bu0305.model.mapper.AttractionMapper;
import com.ssafy.bu0305.model.mapper.HotplaceMapper;

/** 지도 점 조회 : 범위 검증, 너무 넓은 범위, 500개 자르기 */
class AttractionServiceImplMapPointsTest {

    private final AttractionMapper mapper = mock(AttractionMapper.class);
    private final AttractionServiceImpl service = new AttractionServiceImpl(mapper, mock(HotplaceMapper.class));

    private SearchCondition box(double minLat, double maxLat, double minLng, double maxLng) {
        SearchCondition c = new SearchCondition();
        c.setMinLat(minLat);
        c.setMaxLat(maxLat);
        c.setMinLng(minLng);
        c.setMaxLng(maxLng);
        return c;
    }

    private List<MapPoint> points(int n) {
        List<MapPoint> list = new ArrayList<>();
        for (int i = 1; i <= n; i++) {
            MapPoint p = new MapPoint();
            p.setNo(i);
            list.add(p);
        }
        return list;
    }

    @Test
    void 범위가_없으면_400() {
        assertThatThrownBy(() -> service.mapPoints(new SearchCondition()))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("지도 범위");
    }

    @Test
    void 뒤집힌_범위는_400() {
        assertThatThrownBy(() -> service.mapPoints(box(36, 35, 127, 128))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.mapPoints(box(35, 36, 128, 127))).isInstanceOf(ApiException.class);
    }

    @Test
    void 위경도_폭이_3도를_넘으면_조회하지_않고_tooWide() {
        MapPointsResult wideLat = service.mapPoints(box(33, 36.5, 126, 127));
        MapPointsResult wideLng = service.mapPoints(box(35, 36, 124, 128));

        assertThat(wideLat.tooWide()).isTrue();
        assertThat(wideLat.items()).isEmpty();
        assertThat(wideLng.tooWide()).isTrue();
        verify(mapper, never()).selectMapPoints(any());
    }

    @Test
    void 정확히_3도_폭은_조회한다() {
        when(mapper.selectMapPoints(any())).thenReturn(points(3));

        MapPointsResult r = service.mapPoints(box(34, 37, 126, 129));

        assertThat(r.tooWide()).isFalse();
        assertThat(r.truncated()).isFalse();
        assertThat(r.items()).hasSize(3);
        assertThat(r.total()).isEqualTo(3);
        verify(mapper, never()).count(any());
    }

    @Test
    void 개수가_500을_넘으면_500개로_자르고_truncated() {
        // 서비스는 한도+1 개를 요청하고, 501개가 오면 더 있다는 뜻이다
        when(mapper.selectMapPoints(any())).thenReturn(points(501));
        when(mapper.count(any())).thenReturn(612);

        MapPointsResult r = service.mapPoints(box(37, 38, 126, 127));

        assertThat(r.truncated()).isTrue();
        assertThat(r.items()).hasSize(500);
        assertThat(r.total()).isEqualTo(612);
    }

    @Test
    void 정확히_500개면_truncated_아님_그리고_한도_더하기_1을_요청() {
        when(mapper.selectMapPoints(any())).thenAnswer(inv -> {
            SearchCondition c = inv.getArgument(0);
            assertThat(c.getSize()).isEqualTo(501);
            return points(500);
        });

        MapPointsResult r = service.mapPoints(box(37, 38, 126, 127));

        assertThat(r.truncated()).isFalse();
        assertThat(r.items()).hasSize(500);
    }

    @Test
    void 키워드의_LIKE_와일드카드는_이스케이프하고_지역_조건은_비운다() {
        when(mapper.selectMapPoints(any())).thenReturn(List.of());
        SearchCondition c = box(37, 38, 126, 127);
        c.setKeyword(" 50%_off ");
        c.setSidoCode(6);

        service.mapPoints(c);

        assertThat(c.getKeyword()).isEqualTo("50\\%\\_off");
        assertThat(c.getSidoCode()).isNull();
    }
}
