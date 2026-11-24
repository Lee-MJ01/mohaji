package com.ssafy.bu0305.model.dto;

/** 게시판 검색 대상 (XML 에서 enum 값으로만 분기하므로 SQL 인젝션 위험이 없다) */
public enum SearchField {
    TITLE, CONTENT, WRITER
}
