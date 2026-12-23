package com.ssafy.bu0305.model.dto;

import lombok.Data;

/** 게시판 검색 조건 (field 기본값 TITLE, null 이면 MyBatis 분기에서 NPE 가 나므로 항상 값을 가진다) */
@Data
public class BoardSearch {
    private SearchField field = SearchField.TITLE;
    private String keyword;
    /** latest(기본) / views(참여 조회 → 공개 조회 순) */
    private String sort = "latest";
    /** 내 글만 보기 (로그인 사용자가 true 로 요청하면 서비스가 authorUserId 를 채운다) */
    private Boolean mine;
    /** 서비스가 채우는 작성자 필터 (요청 파라미터로 직접 쓰지 않는다) */
    private String authorUserId;
    /** 이 장소를 태그한 글만 (장소 후기 더 보기) */
    private Integer attractionNo;
    private int page = 1;
    private int size = 10;

    /** LIMIT 시작 위치 */
    public long getOffset() {
        return (Math.max(page, 1) - 1L) * size;
    }
}
