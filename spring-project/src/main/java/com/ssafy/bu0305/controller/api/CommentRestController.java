package com.ssafy.bu0305.controller.api;

import java.util.Map;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.bu0305.auth.LoginMember;
import com.ssafy.bu0305.model.dto.Comment;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.service.BoardService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** 댓글 수정·삭제 (작성자) */
@RestController
@RequestMapping("/api/comments")
@RequiredArgsConstructor
public class CommentRestController {

    private final BoardService boardService;

    @PutMapping("/{commentId:\\d+}")
    public Comment modify(@LoginMember Member login, @PathVariable int commentId, @Valid @RequestBody Comment comment) {
        return boardService.modifyComment(login, commentId, comment);
    }

    @DeleteMapping("/{commentId:\\d+}")
    public Map<String, String> remove(@LoginMember Member login, @PathVariable int commentId) {
        boardService.removeComment(login, commentId);
        return Map.of("message", "삭제했어요.");
    }
}
