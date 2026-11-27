package com.ssafy.bu0305.model.dto;

import lombok.Data;

/** 게시판 검색 조건 (field 기본값 TITLE, null 이면 MyBatis 분기에서 NPE 가 나므로 항상 값을 가진다) */
@Data
public class BoardSearch {
    private SearchField field = SearchField.TITLE;
    private String keyword;
    /** latest(기본) / views(참여 조회 → 공개 조회 순) */
    private String sort = "latest";
    private int page = 1;
    private int size = 10;

    /** LIMIT 시작 위치 */
    public int getOffset() {
        return (Math.max(page, 1) - 1) * size;
    }
}
