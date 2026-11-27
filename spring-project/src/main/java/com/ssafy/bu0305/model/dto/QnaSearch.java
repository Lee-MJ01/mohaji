package com.ssafy.bu0305.model.dto;

import lombok.Data;

/** QnA 검색 조건 : key = title / content / writer, status = WAITING / ANSWERED */
@Data
public class QnaSearch {
    private String key = "title";
    private String word;
    private String status;
    /** latest(기본) / views(참여 조회 → 공개 조회 순) */
    private String sort = "latest";
    private int page = 1;
    private int size = 10;

    public int getOffset() {
        return (Math.max(page, 1) - 1) * size;
    }
}
