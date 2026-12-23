package com.ssafy.bu0305.model.dto;

import lombok.Data;

/** 뉴스 목록 조건 : 지역 필터 + 제목 키워드 */
@Data
public class NewsSearch {
    private Integer sidoCode;
    private String keyword;
    private int page = 1;
    private int size = 12;

    public long getOffset() {
        return (Math.max(page, 1) - 1L) * size;
    }
}
