package com.ssafy.bu0305.model.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Board;
import com.ssafy.bu0305.model.dto.Comment;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.mapper.BoardMapper;
import com.ssafy.bu0305.model.mapper.CommentMapper;

@ExtendWith(MockitoExtension.class)
class BoardServiceImplTest {

    @Mock
    BoardMapper boardMapper;
    @Mock
    CommentMapper commentMapper;
    @InjectMocks
    BoardServiceImpl service;

    private Member member(String id, String role) {
        Member m = new Member();
        m.setUserId(id);
        m.setRole(role);
        return m;
    }

    private Board board(int id, String owner) {
        Board b = new Board();
        b.setBoardId(id);
        b.setUserId(owner);
        b.setTitle("제목");
        b.setContent("내용");
        return b;
    }

    private Board edit() {
        Board b = new Board();
        b.setTitle("새 제목");
        b.setContent("새 내용");
        return b;
    }

    @Test
    void 타인의_글을_수정하면_403() {
        when(boardMapper.selectById(1)).thenReturn(board(1, "ssafy"));

        ApiException e = assertThrows(ApiException.class, () -> service.modify(member("traveler1", "USER"), 1, edit()));

        assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
        verify(boardMapper, never()).update(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void 사용자_API로는_관리자라도_남의_글_수정과_삭제가_403() {
        when(boardMapper.selectById(1)).thenReturn(board(1, "ssafy"));
        Member admin = member("admin", "ADMIN");

        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ApiException.class, () -> service.modify(admin, 1, edit())).getStatus());
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ApiException.class, () -> service.remove(admin, 1)).getStatus());

        verify(boardMapper, never()).delete(anyInt());
    }

    @Test
    void 관리자_삭제는_소유자_검사_없이_지우고_지운_글을_돌려준다() {
        when(boardMapper.selectById(1)).thenReturn(board(1, "ssafy"));

        Board removed = service.removeByAdmin(1);

        assertEquals("ssafy", removed.getUserId());
        verify(boardMapper).delete(1);
    }

    @Test
    void 관리자_삭제도_없는_글은_404() {
        when(boardMapper.selectById(99)).thenReturn(null);

        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> service.removeByAdmin(99)).getStatus());
        verify(boardMapper, never()).delete(anyInt());
    }

    @Test
    void 남의_댓글은_관리자라도_사용자_API로_못_지운다() {
        Comment c = new Comment();
        c.setCommentId(5);
        c.setUserId("ssafy");
        when(commentMapper.selectById(5)).thenReturn(c);

        assertEquals(HttpStatus.FORBIDDEN,
                assertThrows(ApiException.class, () -> service.removeComment(member("admin", "ADMIN"), 5)).getStatus());
        verify(commentMapper, never()).delete(anyInt());
    }

    @Test
    void 관리자는_댓글을_소유자_검사_없이_지운다() {
        Comment c = new Comment();
        c.setCommentId(5);
        c.setBoardId(1);
        c.setUserId("ssafy");
        when(commentMapper.selectById(5)).thenReturn(c);

        assertEquals(1, service.removeCommentByAdmin(5).getBoardId());
        verify(commentMapper).delete(5);
    }

    @Test
    void 작성자는_수정과_삭제를_할_수_있다() {
        when(boardMapper.selectById(1)).thenReturn(board(1, "ssafy"));
        Member owner = member("ssafy", "USER");

        service.modify(owner, 1, edit());
        service.remove(owner, 1);

        verify(boardMapper).update(org.mockito.ArgumentMatchers.any());
        verify(boardMapper).delete(1);
    }

    @Test
    void 없는_글은_404() {
        when(boardMapper.selectById(anyInt())).thenReturn(null);

        ApiException e = assertThrows(ApiException.class, () -> service.get(99));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatus());
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ApiException.class, () -> service.remove(member("ssafy", "USER"), 99)).getStatus());
    }

    @Test
    void 빈_제목은_400() {
        Board b = edit();
        b.setTitle("   ");

        ApiException e = assertThrows(ApiException.class, () -> service.write(member("ssafy", "USER"), b));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
    }
}
