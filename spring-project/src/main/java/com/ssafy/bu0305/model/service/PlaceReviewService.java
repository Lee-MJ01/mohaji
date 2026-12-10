package com.ssafy.bu0305.model.service;

import java.util.List;
import java.util.Map;

import com.ssafy.bu0305.model.dto.PlaceReviews;
import com.ssafy.bu0305.model.dto.ReviewSummary;

/** 장소 후기 : 장소를 태그한 게시글을 후기로 모아 보여 준다 (결정 D6) */
public interface PlaceReviewService {

    /** 장소 하나의 후기 집계 + 글 목록 (없는 장소는 404) */
    PlaceReviews reviews(int attractionNo, int page, int size);

    /** 여러 장소의 후기 요약 (후기 있는 장소만 담는다, 최대 100곳) */
    Map<Integer, ReviewSummary> summary(List<Integer> nos);
}
