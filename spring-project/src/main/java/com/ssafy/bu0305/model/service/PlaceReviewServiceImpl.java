package com.ssafy.bu0305.model.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.PlaceReviews;
import com.ssafy.bu0305.model.dto.ReviewItem;
import com.ssafy.bu0305.model.dto.ReviewStat;
import com.ssafy.bu0305.model.dto.ReviewSummary;
import com.ssafy.bu0305.model.mapper.AttractionMapper;
import com.ssafy.bu0305.model.mapper.BoardPlaceMapper;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
// 조회는 트랜잭션을 열지 않는다 : DB 가 멀면 시작·종료 왕복이 조회보다 오래 걸린다
@Transactional(propagation = Propagation.SUPPORTS, readOnly = true)
public class PlaceReviewServiceImpl implements PlaceReviewService {

    static final int MAX_SIZE = 20;
    static final int MAX_SUMMARY = 100;
    static final int EXCERPT_LENGTH = 100;

    private final BoardPlaceMapper boardPlaceMapper;
    private final AttractionMapper attractionMapper;

    @Override
    public PlaceReviews reviews(int attractionNo, int page, int size) {
        if (attractionMapper.selectByNo(attractionNo) == null) {
            throw ApiException.notFound("해당 관광지를 찾을 수 없어요.");
        }
        int p = Math.max(page, 1);
        int s = Math.min(Math.max(size, 1), MAX_SIZE);

        ReviewStat stat = boardPlaceMapper.selectStat(attractionNo);
        int count = stat == null ? 0 : stat.getCount();
        List<ReviewItem> items = count == 0 ? List.of()
                : boardPlaceMapper.selectReviews(attractionNo, s, (p - 1) * s);
        items.forEach(it -> it.setExcerpt(excerpt(it.getExcerpt())));

        Map<Integer, Integer> distribution = new LinkedHashMap<>();
        distribution.put(1, stat == null ? 0 : stat.getR1());
        distribution.put(2, stat == null ? 0 : stat.getR2());
        distribution.put(3, stat == null ? 0 : stat.getR3());
        distribution.put(4, stat == null ? 0 : stat.getR4());
        distribution.put(5, stat == null ? 0 : stat.getR5());
        return new PlaceReviews(count, stat == null ? 0 : stat.getRatedCount(),
                stat == null ? null : round1(stat.getAvgRating()), distribution, items, p, s, (count + s - 1) / s);
    }

    @Override
    public Map<Integer, ReviewSummary> summary(List<Integer> nos) {
        Map<Integer, ReviewSummary> result = new LinkedHashMap<>();
        if (nos == null || nos.isEmpty()) {
            return result;
        }
        List<Integer> distinct = nos.stream().distinct().limit(MAX_SUMMARY).toList();
        for (ReviewStat stat : boardPlaceMapper.selectStats(distinct)) {
            result.put(stat.getAttractionNo(), new ReviewSummary(stat.getCount(), round1(stat.getAvgRating())));
        }
        return result;
    }

    /** 줄바꿈·연속 공백을 한 칸으로 줄이고 100자까지만 (넘으면 말줄임표) */
    static String excerpt(String content) {
        if (content == null) {
            return "";
        }
        String flat = content.replaceAll("\\s+", " ").trim();
        return flat.length() <= EXCERPT_LENGTH ? flat : flat.substring(0, EXCERPT_LENGTH) + "…";
    }

    private static Double round1(Double v) {
        return v == null ? null : Math.round(v * 10) / 10.0;
    }
}
