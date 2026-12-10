package com.ssafy.bu0305.model.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.PlaceReviews;
import com.ssafy.bu0305.model.dto.ReviewItem;
import com.ssafy.bu0305.model.dto.ReviewStat;
import com.ssafy.bu0305.model.dto.ReviewSummary;
import com.ssafy.bu0305.model.mapper.AttractionMapper;
import com.ssafy.bu0305.model.mapper.BoardPlaceMapper;

/** 장소 후기 집계 : 평균 별점·분포·페이지, 요약 일괄, 발췌 */
class PlaceReviewServiceImplTest {

    private final BoardPlaceMapper boardPlaceMapper = mock(BoardPlaceMapper.class);
    private final AttractionMapper attractionMapper = mock(AttractionMapper.class);
    private final PlaceReviewServiceImpl service = new PlaceReviewServiceImpl(boardPlaceMapper, attractionMapper);

    private ReviewStat stat(int no, int count, int rated, Double avg, int... r) {
        ReviewStat s = new ReviewStat();
        s.setAttractionNo(no);
        s.setCount(count);
        s.setRatedCount(rated);
        s.setAvgRating(avg);
        s.setR1(r.length > 0 ? r[0] : 0);
        s.setR2(r.length > 1 ? r[1] : 0);
        s.setR3(r.length > 2 ? r[2] : 0);
        s.setR4(r.length > 3 ? r[3] : 0);
        s.setR5(r.length > 4 ? r[4] : 0);
        return s;
    }

    @Test
    void 없는_장소는_404() {
        when(attractionMapper.selectByNo(9)).thenReturn(null);

        assertThatThrownBy(() -> service.reviews(9, 1, 5)).isInstanceOf(ApiException.class);
    }

    @Test
    void 후기가_없으면_빈_집계() {
        when(attractionMapper.selectByNo(1)).thenReturn(new Attraction());
        when(boardPlaceMapper.selectStat(1)).thenReturn(null);

        PlaceReviews r = service.reviews(1, 1, 5);

        assertThat(r.count()).isZero();
        assertThat(r.avgRating()).isNull();
        assertThat(r.items()).isEmpty();
        assertThat(r.distribution()).containsEntry(5, 0).hasSize(5);
        verify(boardPlaceMapper, never()).selectReviews(anyInt(), anyInt(), anyInt());
    }

    @Test
    void 평균은_소수_첫째_자리_분포와_페이지_계산() {
        when(attractionMapper.selectByNo(1)).thenReturn(new Attraction());
        // 별점 5개 중 평균 4.2666 → 4.3 (글은 6개 : 하나는 별점 없음)
        when(boardPlaceMapper.selectStat(1)).thenReturn(stat(1, 6, 5, 4.2666, 0, 0, 1, 2, 2));
        ReviewItem item = new ReviewItem();
        item.setExcerpt("가".repeat(150));
        when(boardPlaceMapper.selectReviews(1, 5, 5)).thenReturn(new ArrayList<>(List.of(item)));

        PlaceReviews r = service.reviews(1, 2, 5);

        assertThat(r.count()).isEqualTo(6);
        assertThat(r.ratedCount()).isEqualTo(5);
        assertThat(r.avgRating()).isEqualTo(4.3);
        assertThat(r.distribution()).containsEntry(3, 1).containsEntry(4, 2).containsEntry(5, 2);
        assertThat(r.totalPages()).isEqualTo(2);
        assertThat(r.items().get(0).getExcerpt()).hasSize(101).endsWith("…");
    }

    @Test
    void 별점이_하나도_없으면_평균은_null이지만_글_수는_센다() {
        when(attractionMapper.selectByNo(1)).thenReturn(new Attraction());
        when(boardPlaceMapper.selectStat(1)).thenReturn(stat(1, 2, 0, null));
        when(boardPlaceMapper.selectReviews(1, 5, 0)).thenReturn(new ArrayList<>());

        PlaceReviews r = service.reviews(1, 0, 99); // 쪽 번호는 1로, 크기는 20 이하로 보정

        assertThat(r.count()).isEqualTo(2);
        assertThat(r.avgRating()).isNull();
        assertThat(r.page()).isEqualTo(1);
        assertThat(r.size()).isEqualTo(20);
    }

    @Test
    void 요약은_후기_있는_장소만_담고_100곳까지만_조회한다() {
        when(boardPlaceMapper.selectStats(anyList())).thenReturn(List.of(stat(3, 5, 4, 3.75), stat(7, 1, 0, null)));

        Map<Integer, ReviewSummary> m = service.summary(List.of(3, 3, 7, 8));

        assertThat(m).containsOnlyKeys(3, 7);
        assertThat(m.get(3)).isEqualTo(new ReviewSummary(5, 3.8));
        assertThat(m.get(7).avg()).isNull();
        verify(boardPlaceMapper).selectStats(List.of(3, 7, 8)); // 중복 제거

        List<Integer> many = new ArrayList<>();
        for (int i = 1; i <= 150; i++) {
            many.add(i);
        }
        service.summary(many);
        verify(boardPlaceMapper).selectStats(many.subList(0, 100));
    }

    @Test
    void 번호가_없으면_조회하지_않는다() {
        assertThat(service.summary(List.of())).isEmpty();
        assertThat(service.summary(null)).isEmpty();
        verify(boardPlaceMapper, never()).selectStats(anyList());
    }

    @Test
    void 발췌는_공백을_줄이고_100자에서_자른다() {
        assertThat(PlaceReviewServiceImpl.excerpt("  첫 줄\n\n둘째   줄 ")).isEqualTo("첫 줄 둘째 줄");
        assertThat(PlaceReviewServiceImpl.excerpt("a".repeat(100))).hasSize(100);
        assertThat(PlaceReviewServiceImpl.excerpt(null)).isEmpty();
    }
}
