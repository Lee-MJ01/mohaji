package com.ssafy.bu0305.controller.api;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.bu0305.auth.LoginMember;
import com.ssafy.bu0305.auth.Viewer;
import com.ssafy.bu0305.model.dto.Board;
import com.ssafy.bu0305.model.dto.BoardSearch;
import com.ssafy.bu0305.model.dto.Comment;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.PageResponse;
import com.ssafy.bu0305.model.dto.ViewTarget;
import com.ssafy.bu0305.model.service.BoardService;
import com.ssafy.bu0305.model.service.ViewCountService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** 공유게시판 (F110) : 목록·상세는 공개, 쓰기·수정·삭제는 로그인 + 작성자 확인(서비스) */
@RestController
@RequestMapping("/api/boards")
@RequiredArgsConstructor
public class BoardRestController {

    private final BoardService boardService;
    private final ViewCountService viewCountService;

    @GetMapping
    public PageResponse<Board> list(@ModelAttribute BoardSearch cond, @LoginMember(required = false) Member login) {
        return boardService.list(cond, login);
    }

    /** 상세 : 조회수는 ViewCountService 규칙(같은 시청자 30분 1회, 봇 제외)으로 센다 */
    @GetMapping("/{id:\\d+}")
    public Board detail(@PathVariable int id, Viewer viewer) {
        Board board = boardService.get(id);
        if (viewCountService.countView(ViewTarget.BOARD, id, viewer)) {
            board.setHit(board.getHit() + 1);
        }
        return board;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Integer> write(@LoginMember Member login, @Valid @RequestBody Board board) {
        return Map.of("id", boardService.write(login, board));
    }

    @PutMapping("/{id:\\d+}")
    public Map<String, String> modify(@LoginMember Member login, @PathVariable int id, @Valid @RequestBody Board board) {
        boardService.modify(login, id, board);
        return Map.of("message", "수정했어요.");
    }

    @DeleteMapping("/{id:\\d+}")
    public Map<String, String> remove(@LoginMember Member login, @PathVariable int id) {
        boardService.remove(login, id);
        return Map.of("message", "삭제했어요.");
    }

    // ---------- 댓글 ----------

    @GetMapping("/{id:\\d+}/comments")
    public List<Comment> comments(@PathVariable int id) {
        return boardService.comments(id);
    }

    @PostMapping("/{id:\\d+}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public Comment addComment(@LoginMember Member login, @PathVariable int id, @Valid @RequestBody Comment comment) {
        return boardService.addComment(login, id, comment);
    }
}
