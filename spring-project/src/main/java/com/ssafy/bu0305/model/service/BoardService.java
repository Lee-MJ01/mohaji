package com.ssafy.bu0305.model.service;

import java.util.List;

import com.ssafy.bu0305.model.dto.Board;
import com.ssafy.bu0305.model.dto.BoardSearch;
import com.ssafy.bu0305.model.dto.Comment;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.PageResponse;

/** 공유게시판 + 댓글 (F110) */
public interface BoardService {

    PageResponse<Board> list(BoardSearch cond);

    /** 상세. countHit 이 true 면 조회수를 1 올린 뒤 조회 */
    Board get(int boardId, boolean countHit);

    int write(Member login, Board board);

    void modify(Member login, int boardId, Board board);

    void remove(Member login, int boardId);

    List<Comment> comments(int boardId);

    Comment addComment(Member login, int boardId, Comment comment);

    void removeComment(Member login, int commentId);
}
