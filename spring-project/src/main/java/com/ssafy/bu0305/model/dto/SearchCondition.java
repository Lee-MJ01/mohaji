package com.ssafy.bu0305.model.dto;

import lombok.Data;

/** 관광지 검색 조건 (null 인 조건은 WHERE 에서 빠진다) */
@Data
public class SearchCondition {
    private Integer sidoCode;
    private Integer gugunCode;
    private Integer contentTypeId;
    private String keyword;
    private int page = 1;
    private int size = 12;

    /** LIMIT 시작 위치 */
    public int getOffset() {
        return (Math.max(page, 1) - 1) * size;
    }
}
