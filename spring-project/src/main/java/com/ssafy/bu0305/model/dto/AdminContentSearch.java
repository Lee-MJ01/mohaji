package com.ssafy.bu0305.model.dto;

import lombok.Data;

/** 콘텐츠 관리 검색 조건 : type = board / comment / hotplace / qna */
@Data
public class AdminContentSearch {
    private String type = "board";
    private String keyword;
    private int page = 1;
    private int size = 10;

    public long getOffset() {
        return (Math.max(page, 1) - 1L) * size;
    }
}
