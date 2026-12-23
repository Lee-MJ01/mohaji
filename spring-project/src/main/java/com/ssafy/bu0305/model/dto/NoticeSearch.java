package com.ssafy.bu0305.model.dto;

import lombok.Data;

/** 공지 검색 조건 : 제목+본문 키워드 */
@Data
public class NoticeSearch {
    private String keyword;
    private int page = 1;
    private int size = 10;

    public long getOffset() {
        return (Math.max(page, 1) - 1L) * size;
    }
}
