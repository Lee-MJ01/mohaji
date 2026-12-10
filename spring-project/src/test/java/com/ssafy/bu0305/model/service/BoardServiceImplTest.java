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
import com.ssafy.bu0305.model.mapper.BoardPlaceMapper;
import com.ssafy.bu0305.model.mapper.CommentMapper;

@ExtendWith(MockitoExtension.class)
class BoardServiceImplTest {

    @Mock
    BoardMapper boardMapper;
    @Mock
    CommentMapper commentMapper;
    @Mock
    BoardPlaceMapper boardPlaceMapper;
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

    @Test
    void 댓글_수정은_작성자만_가능하고_빈_내용은_400() {
        Comment existing = new Comment();
        existing.setCommentId(7);
        existing.setUserId("ssafy");
        existing.setContent("원래 댓글");
        Comment updated = new Comment();
        updated.setCommentId(7);
        updated.setUserId("ssafy");
        updated.setContent("고친 댓글");
        when(commentMapper.selectById(7)).thenReturn(existing, updated);

        Comment editReq = new Comment();
        editReq.setContent("  고친 댓글  ");
        Comment res = service.modifyComment(member("ssafy", "USER"), 7, editReq);
        assertEquals("고친 댓글", res.getContent());
        verify(commentMapper).update(7, "고친 댓글");

        // 타인은 403
        when(commentMapper.selectById(7)).thenReturn(existing);
        assertEquals(HttpStatus.FORBIDDEN,
                assertThrows(ApiException.class, () -> service.modifyComment(member("other", "USER"), 7, editReq)).getStatus());

        // 빈 내용은 400
        Comment empty = new Comment();
        empty.setContent("   ");
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ApiException.class, () -> service.modifyComment(member("ssafy", "USER"), 7, empty)).getStatus());
    }

    @Test
    void 내글만_필터는_로그인_사용자만_조회한다() {
        com.ssafy.bu0305.model.dto.BoardSearch cond = new com.ssafy.bu0305.model.dto.BoardSearch();
        cond.setMine(true);
        assertEquals(0, service.list(cond, null).getTotal());

        when(boardMapper.count(cond)).thenReturn(0);
        service.list(cond, member("ssafy", "USER"));
        assertEquals("ssafy", cond.getAuthorUserId());
    }

    // ---------- 장소 태그·별점 (장소 후기) ----------

    private Board review(java.util.List<Integer> nos, Integer rating) {
        Board b = edit();
        b.setAttractionNos(nos);
        b.setRating(rating);
        return b;
    }

    /** 실제 DB 는 글 번호를 채워 주므로 목에서도 42번을 채운다 */
    private void insertAssignsId() {
        when(boardMapper.insert(org.mockito.ArgumentMatchers.any())).thenAnswer(inv -> {
            ((Board) inv.getArgument(0)).setBoardId(42);
            return 1;
        });
    }

    @Test
    void 장소를_태그하고_별점을_남기면_글과_함께_저장된다() {
        insertAssignsId();
        when(boardPlaceMapper.countExisting(java.util.List.of(10, 20))).thenReturn(2);
        Board b = review(java.util.Arrays.asList(10, 20, 10), 4); // 중복은 한 번만

        service.write(member("ssafy", "USER"), b);

        verify(boardMapper).insert(b);
        assertEquals(4, b.getRating());
        verify(boardPlaceMapper).insertAll(42, java.util.List.of(10, 20));
    }

    @Test
    void 장소는_최대_5곳까지_6곳이면_400() {
        Board b = review(java.util.List.of(1, 2, 3, 4, 5, 6), null);

        ApiException e = assertThrows(ApiException.class, () -> service.write(member("ssafy", "USER"), b));

        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        verify(boardMapper, never()).insert(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void 별점은_1에서_5점만_허용한다() {
        when(boardPlaceMapper.countExisting(java.util.List.of(10))).thenReturn(1);

        for (int bad : new int[] {0, 6, -1}) {
            ApiException e = assertThrows(ApiException.class,
                    () -> service.write(member("ssafy", "USER"), review(java.util.List.of(10), bad)));
            assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        }
        verify(boardMapper, never()).insert(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void 없는_장소가_있으면_400() {
        when(boardPlaceMapper.countExisting(java.util.List.of(10, 99999))).thenReturn(1);

        ApiException e = assertThrows(ApiException.class,
                () -> service.write(member("ssafy", "USER"), review(java.util.List.of(10, 99999), 5)));

        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
    }

    @Test
    void 장소_태그가_없는_글의_별점은_버린다() {
        insertAssignsId();
        Board none = review(java.util.List.of(), 5);
        Board omitted = review(null, 3);

        service.write(member("ssafy", "USER"), none);
        service.write(member("ssafy", "USER"), omitted);

        assertEquals(null, none.getRating());
        assertEquals(null, omitted.getRating());
        verify(boardPlaceMapper, never()).insertAll(anyInt(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void 수정할_때_태그를_보내면_통째로_바꾸고_안_보내면_그대로_둔다() {
        when(boardMapper.selectById(1)).thenReturn(board(1, "ssafy"));
        when(boardPlaceMapper.countExisting(java.util.List.of(7))).thenReturn(1);
        Member owner = member("ssafy", "USER");

        service.modify(owner, 1, review(java.util.List.of(7), 2));
        verify(boardPlaceMapper).deleteByBoard(1);
        verify(boardPlaceMapper).insertAll(1, java.util.List.of(7));

        org.mockito.Mockito.clearInvocations(boardPlaceMapper);
        service.modify(owner, 1, edit()); // attractionNos == null
        verify(boardPlaceMapper, never()).deleteByBoard(anyInt());
        verify(boardPlaceMapper, never()).insertAll(anyInt(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void 타인의_글_태그는_바꿀_수_없다() {
        when(boardMapper.selectById(1)).thenReturn(board(1, "ssafy"));

        ApiException e = assertThrows(ApiException.class,
                () -> service.modify(member("traveler1", "USER"), 1, review(java.util.List.of(7), 5)));

        assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
        verify(boardPlaceMapper, never()).deleteByBoard(anyInt());
    }
}
