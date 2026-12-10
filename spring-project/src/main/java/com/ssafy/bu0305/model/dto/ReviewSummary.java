package com.ssafy.bu0305.model.dto;

/** 지도 팝업·목록 카드용 후기 요약 : avg 는 별점 남긴 글이 없으면 null (소수 첫째 자리) */
public record ReviewSummary(int count, Double avg) {
}
