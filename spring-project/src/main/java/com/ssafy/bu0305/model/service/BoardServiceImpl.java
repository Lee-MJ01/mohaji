package com.ssafy.bu0305.model.service;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Board;
import com.ssafy.bu0305.model.dto.BoardSearch;
import com.ssafy.bu0305.model.dto.Comment;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.PageResponse;
import com.ssafy.bu0305.model.dto.SearchField;
import com.ssafy.bu0305.model.mapper.BoardMapper;
import com.ssafy.bu0305.model.mapper.BoardPlaceMapper;
import com.ssafy.bu0305.model.mapper.CommentMapper;
import com.ssafy.bu0305.notification.NotificationService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
// 조회는 트랜잭션을 열지 않는다 : DB 가 멀면 시작·종료 왕복이 조회보다 오래 걸린다
@Transactional(propagation = Propagation.SUPPORTS, readOnly = true)
public class BoardServiceImpl implements BoardService {

    private static final int MAX_SIZE = 50;
    /** 글 하나에 태그할 수 있는 장소 수 */
    static final int MAX_PLACES = 5;

    private final BoardMapper boardMapper;
    private final CommentMapper commentMapper;
    private final BoardPlaceMapper boardPlaceMapper;
    private NotificationService notifications;

    @Autowired(required = false)
    void setNotificationService(NotificationService notifications) {
        this.notifications = notifications;
    }

    @Override
    public PageResponse<Board> list(BoardSearch cond) {
        return list(cond, null);
    }

    @Override
    public PageResponse<Board> list(BoardSearch cond, Member login) {
        cond.setPage(Math.max(cond.getPage(), 1));
        cond.setSize(Math.min(Math.max(cond.getSize(), 1), MAX_SIZE));
        cond.setAuthorUserId(null);
        if (Boolean.TRUE.equals(cond.getMine())) {
            if (login == null) {
                return new PageResponse<>(List.of(), 0, cond.getPage(), cond.getSize());
            }
            cond.setAuthorUserId(login.getUserId());
        }
        if (cond.getField() == null) {
            cond.setField(SearchField.TITLE);
        }
        String keyword = cond.getKeyword() == null ? "" : cond.getKeyword().trim();
        cond.setKeyword(keyword.isEmpty() ? null
                : keyword.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_"));

        int total = boardMapper.count(cond);
        List<Board> items = total == 0 ? List.of() : boardMapper.selectList(cond);
        return new PageResponse<>(items, total, cond.getPage(), cond.getSize());
    }

    @Override
    @Transactional
    public Board get(int boardId) {
        Board board = boardMapper.selectById(boardId);
        if (board == null) {
            throw ApiException.notFound("게시글을 찾을 수 없어요.");
        }
        board.setPlaces(boardPlaceMapper.selectByBoard(boardId));
        return board;
    }

    @Override
    @Transactional
    public int write(Member login, Board board) {
        validate(board);
        List<Integer> nos = normalizePlaces(board);
        if (nos == null || nos.isEmpty()) {
            board.setRating(null); // 장소 태그 없는 새 글에는 별점을 두지 않는다
        }
        board.setUserId(login.getUserId());
        boardMapper.insert(board);
        if (nos != null && !nos.isEmpty()) {
            boardPlaceMapper.insertAll(board.getBoardId(), nos);
        }
        return board.getBoardId();
    }

    @Override
    @Transactional
    public void modify(Member login, int boardId, Board board) {
        getOwned(boardId, login);
        validate(board);
        List<Integer> nos = normalizePlaces(board); // null 이면 태그·별점은 그대로 둔다
        board.setBoardId(boardId);
        boardMapper.update(board);
        if (nos != null) {
            boardPlaceMapper.deleteByBoard(boardId);
            if (!nos.isEmpty()) {
                boardPlaceMapper.insertAll(boardId, nos);
            }
        }
    }

    @Override
    @Transactional
    public void remove(Member login, int boardId) {
        getOwned(boardId, login);
        boardMapper.delete(boardId); // 댓글은 ON DELETE CASCADE
    }

    @Override
    @Transactional
    public Board removeByAdmin(int boardId) {
        Board b = get(boardId);
        boardMapper.delete(boardId);
        return b;
    }

    @Override
    public List<Comment> comments(int boardId) {
        return commentMapper.selectByBoard(boardId);
    }

    @Override
    @Transactional
    public Comment addComment(Member login, int boardId, Comment comment) {
        Board board = boardMapper.selectById(boardId);
        if (board == null) {
            throw ApiException.notFound("게시글을 찾을 수 없어요.");
        }
        String content = comment.getContent() == null ? "" : comment.getContent().trim();
        if (content.isEmpty() || content.length() > 500) {
            throw ApiException.badRequest("댓글은 1~500자로 입력해 주세요.");
        }
        comment.setContent(content);
        comment.setBoardId(boardId);
        comment.setUserId(login.getUserId());
        commentMapper.insert(comment);
        if (notifications != null) {
            String writerName = login.getUserName() != null ? login.getUserName() : login.getUserId();
            notifications.notify(board.getUserId(), "BOARD_COMMENT", "내 글에 댓글이 달렸어요",
                    writerName + "님이 '" + board.getTitle() + "' 글에 댓글을 남겼어요.",
                    "/boards/" + boardId, login.getUserId());
        }
        return commentMapper.selectById(comment.getCommentId());
    }

    @Override
    @Transactional
    public Comment modifyComment(Member login, int commentId, Comment comment) {
        Comment existing = commentMapper.selectById(commentId);
        if (existing == null) {
            throw ApiException.notFound("댓글을 찾을 수 없어요.");
        }
        if (!existing.getUserId().equals(login.getUserId())) {
            throw ApiException.forbidden("작성자만 수정할 수 있어요.");
        }
        String content = comment == null || comment.getContent() == null ? "" : comment.getContent().trim();
        if (content.isEmpty() || content.length() > 500) {
            throw ApiException.badRequest("댓글은 1~500자로 입력해 주세요.");
        }
        commentMapper.update(commentId, content);
        return commentMapper.selectById(commentId);
    }

    @Override
    @Transactional
    public void removeComment(Member login, int commentId) {
        Comment c = commentMapper.selectById(commentId);
        if (c == null) {
            throw ApiException.notFound("댓글을 찾을 수 없어요.");
        }
        if (!c.getUserId().equals(login.getUserId())) {
            throw ApiException.forbidden("작성자만 할 수 있어요.");
        }
        commentMapper.delete(commentId);
    }

    @Override
    @Transactional
    public Comment removeCommentByAdmin(int commentId) {
        Comment c = commentMapper.selectById(commentId);
        if (c == null) {
            throw ApiException.notFound("댓글을 찾을 수 없어요.");
        }
        commentMapper.delete(commentId);
        return c;
    }

    // ------------------------------------------------------------------

    /** 글 조회 + 작성자 확인 */
    private Board getOwned(int boardId, Member login) {
        Board b = boardMapper.selectById(boardId);
        if (b == null) {
            throw ApiException.notFound("게시글을 찾을 수 없어요.");
        }
        if (!b.getUserId().equals(login.getUserId())) {
            throw ApiException.forbidden("작성자만 할 수 있어요.");
        }
        return b;
    }

    /**
     * 장소 태그(최대 5곳, 중복 제거, 실제 있는 관광지)와 별점(1~5, 태그가 있을 때만)을 확인하고 다듬는다.
     * attractionNos 가 null 이면 태그를 건드리지 않는다는 뜻이라 null 을 돌려준다.
     */
    private List<Integer> normalizePlaces(Board board) {
        List<Integer> raw = board.getAttractionNos();
        if (raw == null) {
            if (board.getRating() != null) {
                checkRating(board.getRating());
            }
            return null;
        }
        List<Integer> nos = raw.stream().filter(java.util.Objects::nonNull).distinct().toList();
        if (nos.size() > MAX_PLACES) {
            throw ApiException.badRequest("장소는 " + MAX_PLACES + "곳까지 태그할 수 있어요.");
        }
        if (!nos.isEmpty() && boardPlaceMapper.countExisting(nos) != nos.size()) {
            throw ApiException.badRequest("찾을 수 없는 장소가 있어요. 다시 골라 주세요.");
        }
        if (board.getRating() != null) {
            checkRating(board.getRating());
        }
        if (nos.isEmpty()) {
            board.setRating(null); // 장소를 태그하지 않은 글의 별점은 의미가 없다
        }
        board.setAttractionNos(nos);
        return nos;
    }

    private static void checkRating(int rating) {
        if (rating < 1 || rating > 5) {
            throw ApiException.badRequest("별점은 1~5점으로 남겨 주세요.");
        }
    }

    private void validate(Board board) {
        String title = board.getTitle() == null ? "" : board.getTitle().trim();
        String content = board.getContent() == null ? "" : board.getContent().trim();
        if (title.isEmpty() || title.length() > 100) {
            throw ApiException.badRequest("제목은 1~100자로 입력해 주세요.");
        }
        if (content.isEmpty() || content.length() > 5000) {
            throw ApiException.badRequest("내용은 1~5000자로 입력해 주세요.");
        }
        board.setTitle(title);
        board.setContent(content);
    }
}
