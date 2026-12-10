package com.ssafy.bu0305.model.dto;

import java.util.List;
import java.util.Map;

/** 장소 후기 화면 응답 : 집계(distribution = 별점 1~5 별 글 수) + 글 목록(페이지) */
public record PlaceReviews(int count, int ratedCount, Double avgRating, Map<Integer, Integer> distribution,
        List<ReviewItem> items, int page, int size, int totalPages) {
}
