package com.ssafy.bu0305.ai.resource.dto;

import com.ssafy.bu0305.model.dto.Board;

/** 공유게시판 여행 후기 한 건 (제목과 앞부분만) */
public record ReviewInfo(int boardId, String title, String snippet, String author, int hit) {

    private static final int SNIPPET_MAX = 120;

    public static ReviewInfo from(Board b) {
        String c = b.getContent() == null ? "" : b.getContent().strip();
        if (c.length() > SNIPPET_MAX) {
            c = c.substring(0, SNIPPET_MAX) + "…";
        }
        return new ReviewInfo(b.getBoardId() == null ? 0 : b.getBoardId(), b.getTitle(), c, b.getUserName(),
                b.getHit());
    }
}
