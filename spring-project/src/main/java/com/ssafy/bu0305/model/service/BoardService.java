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

    default PageResponse<Board> list(BoardSearch cond, Member login) {
        return list(cond);
    }

    /** 상세 (조회수는 ViewCountService 가 센다) */
    Board get(int boardId);

    int write(Member login, Board board);

    void modify(Member login, int boardId, Board board);

    void remove(Member login, int boardId);

    /** 관리자 삭제 (소유자 검사 없음) : 지운 글을 돌려준다. 없으면 404 */
    Board removeByAdmin(int boardId);

    List<Comment> comments(int boardId);

    Comment addComment(Member login, int boardId, Comment comment);

    Comment modifyComment(Member login, int commentId, Comment comment);

    void removeComment(Member login, int commentId);

    /** 관리자 삭제 (소유자 검사 없음) : 지운 댓글을 돌려준다. 없으면 404 */
    Comment removeCommentByAdmin(int commentId);
}
