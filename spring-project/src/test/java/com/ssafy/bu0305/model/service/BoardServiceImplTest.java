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
    void 관리자라도_남의_글_수정은_403_삭제는_허용() {
        when(boardMapper.selectById(1)).thenReturn(board(1, "ssafy"));
        Member admin = member("admin", "ADMIN");

        assertThrows(ApiException.class, () -> service.modify(admin, 1, edit()));
        service.remove(admin, 1);

        verify(boardMapper).delete(1);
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

        ApiException e = assertThrows(ApiException.class, () -> service.get(99, false));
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
