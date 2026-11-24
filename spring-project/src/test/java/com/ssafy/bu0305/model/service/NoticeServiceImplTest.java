package com.ssafy.bu0305.model.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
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
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.Notice;
import com.ssafy.bu0305.model.mapper.NoticeMapper;

@ExtendWith(MockitoExtension.class)
class NoticeServiceImplTest {

    @Mock
    NoticeMapper noticeMapper;
    @InjectMocks
    NoticeServiceImpl service;

    private Member member(String id, String role) {
        Member m = new Member();
        m.setUserId(id);
        m.setRole(role);
        return m;
    }

    private Notice notice() {
        Notice n = new Notice();
        n.setTitle("공지 제목");
        n.setContent("공지 내용");
        return n;
    }

    @Test
    void 일반_회원은_등록_수정_삭제가_모두_403() {
        Member user = member("ssafy", "USER");

        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ApiException.class, () -> service.write(user, notice())).getStatus());
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ApiException.class, () -> service.modify(user, 1, notice())).getStatus());
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ApiException.class, () -> service.remove(user, 1)).getStatus());
        verify(noticeMapper, never()).insert(any());
    }

    @Test
    void 관리자는_등록하고_pinned_기본값은_false() {
        Notice n = notice();
        n.setPinned(null);
        when(noticeMapper.insert(any())).thenAnswer(inv -> {
            ((Notice) inv.getArgument(0)).setNoticeId(3);
            return 1;
        });

        assertEquals(3, service.write(member("admin", "ADMIN"), n));
        assertEquals(false, n.getPinned());
        assertEquals("admin", n.getUserId());
    }

    @Test
    void 없는_공지는_404() {
        when(noticeMapper.selectById(9)).thenReturn(null);

        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> service.get(9, false)).getStatus());
    }
}
