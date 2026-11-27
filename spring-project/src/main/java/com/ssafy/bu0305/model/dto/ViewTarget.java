package com.ssafy.bu0305.model.dto;

import java.util.Arrays;
import java.util.Optional;

/**
 * 조회수를 세는 대상. table·idColumn 은 ViewLogMapper 의 ${} 에 그대로 들어가므로
 * 반드시 이 enum 상수로만 만든다 (사용자 입력 문자열을 SQL 에 넣지 않는다).
 */
public enum ViewTarget {
    BOARD("boards", "boards", "board_id"),
    NOTICE("notices", "notices", "notice_id"),
    QNA("qna", "qna_questions", "qna_id"),
    HOTPLACE("hotplaces", "hotplaces", "hotplace_id"),
    PLAN("plans", "plans", "plan_id");

    /** URL 경로 조각 (POST /api/views/{path}/{id}/engaged) */
    private final String path;
    private final String table;
    private final String idColumn;

    ViewTarget(String path, String table, String idColumn) {
        this.path = path;
        this.table = table;
        this.idColumn = idColumn;
    }

    public String getPath() {
        return path;
    }

    public String getTable() {
        return table;
    }

    public String getIdColumn() {
        return idColumn;
    }

    public static Optional<ViewTarget> fromPath(String path) {
        return Arrays.stream(values()).filter(t -> t.path.equals(path)).findFirst();
    }
}
