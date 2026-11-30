package com.ssafy.bu0305.model.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.AdminAccountForm;
import com.ssafy.bu0305.model.dto.AdminContentSearch;
import com.ssafy.bu0305.model.dto.Board;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.Notice;
import com.ssafy.bu0305.model.mapper.AdminMapper;
import com.ssafy.bu0305.model.mapper.AttractionMapper;
import com.ssafy.bu0305.model.mapper.RegionMapper;

@ExtendWith(MockitoExtension.class)
class AdminServiceImplTest {

    @Mock
    AdminMapper adminMapper;
    @Mock
    AttractionMapper attractionMapper;
    @Mock
    RegionMapper regionMapper;
    @Mock
    FileStorageService fileStorage;
    @Mock
    MemberService memberService;
    @Mock
    NoticeService noticeService;
    @Mock
    QnaService qnaService;
    @Mock
    BoardService boardService;
    @Mock
    HotplaceService hotplaceService;
    @Mock
    NewsService newsService;
    @Mock
    AdminLogService logService;
    @InjectMocks
    AdminServiceImpl service;

    private Member member(String id, String role) {
        Member m = new Member();
        m.setUserId(id);
        m.setRole(role);
        return m;
    }

    private Member admin() {
        return member("admin", "ADMIN");
    }

    @Test
    void 관리자_로그인은_ADMIN만_통과하고_USER는_null() {
        when(memberService.login("admin", "pw")).thenReturn(member("admin", "ADMIN"));
        when(memberService.login("user1", "pw")).thenReturn(member("user1", "USER"));
        when(memberService.login("nobody", "pw")).thenReturn(null);

        assertNotNull(service.login("admin", "pw"));
        assertNull(service.login("user1", "pw"));
        assertNull(service.login("nobody", "pw"));
    }

    @Test
    void 계정_추가는_이메일을_나눠_회원가입_검증을_재사용하고_기록한다() {
        service.createAccount(admin(), new AdminAccountForm("newadmin", "새관리자", " newadmin@ssafy.com ", "temp-pass-1"));

        ArgumentCaptor<Member> captor = ArgumentCaptor.forClass(Member.class);
        verify(memberService).createAdmin(captor.capture());
        assertEquals("newadmin", captor.getValue().getEmailId());
        assertEquals("ssafy.com", captor.getValue().getEmailDomain());
        assertEquals("temp-pass-1", captor.getValue().getUserPw()); // 해시는 MemberService 가 한다
        verify(logService).record(any(), eq("ACCOUNT_CREATE"), eq("ACCOUNT"), any(), any());
    }

    @Test
    void 이메일_형식이_틀리면_400이고_계정도_기록도_없다() {
        for (String bad : new String[] { "plain", "@ssafy.com", "a@", "a@b@c.com", "" }) {
            ApiException e = assertThrows(ApiException.class,
                    () -> service.createAccount(admin(), new AdminAccountForm("newadmin", "이름", bad, "temp-pass-1")));
            assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        }
        verify(memberService, never()).createAdmin(any());
        verify(logService, never()).record(any(), any(), any(), any(), any());
    }

    @Test
    void 가입_검증에서_실패하면_기록을_남기지_않는다() {
        org.mockito.Mockito.doThrow(ApiException.conflict("이미 사용 중인 아이디예요.")).when(memberService).createAdmin(any());

        assertThrows(ApiException.class,
                () -> service.createAccount(admin(), new AdminAccountForm("taken", "이름", "a@ssafy.com", "temp-pass-1")));

        verify(logService, never()).record(any(), any(), any(), any(), any());
    }

    @Test
    void 비밀번호_변경은_MemberService에_맡기고_기록한다() {
        service.changePassword(admin(), "old-pass-1", "new-pass-1");

        verify(memberService).changePassword("admin", "old-pass-1", "new-pass-1");
        verify(logService).record(any(), eq("PASSWORD_CHANGE"), eq("ACCOUNT"), eq("admin"), any());
    }

    @Test
    void 공지_등록은_작성자를_관리자로_저장하고_기록한다() {
        Notice n = new Notice();
        n.setTitle("제목");
        n.setContent("내용");
        when(noticeService.write(any(), any())).thenReturn(7);

        assertEquals(7, service.writeNotice(admin(), n));

        verify(logService).record(any(), eq("NOTICE_CREATE"), eq("NOTICE"), eq(7), eq("공지 등록: 제목"));
    }

    @Test
    void 게시글_삭제는_removeByAdmin을_부르고_기록한다() {
        Board b = new Board();
        b.setTitle("글");
        b.setUserId("ssafy");
        when(boardService.removeByAdmin(3)).thenReturn(b);

        service.removeBoard(admin(), 3);

        verify(logService).record(any(), eq("BOARD_DELETE"), eq("BOARD"), eq(3), any());
    }

    @Test
    void 없는_글_삭제는_예외가_그대로_나가고_기록이_없다() {
        when(boardService.removeByAdmin(99)).thenThrow(ApiException.notFound("게시글을 찾을 수 없어요."));

        assertThrows(ApiException.class, () -> service.removeBoard(admin(), 99));

        verify(logService, never()).record(any(), any(), any(), any(), any());
    }

    @Test
    void 콘텐츠_목록은_허용된_종류만_받고_크기를_제한한다() {
        AdminContentSearch bad = new AdminContentSearch();
        bad.setType("members; DROP TABLE members");
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> service.contents(bad)).getStatus());
        verify(adminMapper, never()).countContents(any());

        AdminContentSearch ok = new AdminContentSearch();
        ok.setType("comment");
        ok.setSize(10_000);
        ok.setKeyword(" 100%_ ");
        service.contents(ok);
        assertEquals(50, ok.getSize());
        assertEquals("100\\%\\_", ok.getKeyword());
    }

    @Test
    void 뉴스_수집은_새_기사_수를_기록한다() {
        when(newsService.crawl()).thenReturn(4);

        assertEquals(4, service.crawlNews(admin()));

        verify(logService).record(any(), eq("NEWS_CRAWL"), eq("NEWS"), any(), eq("뉴스 수집: 새 기사 4건"));
    }

    @Test
    void 관광지_삭제는_계획에_담긴_건_409이고_기록이_없다() {
        com.ssafy.bu0305.model.dto.Attraction a = new com.ssafy.bu0305.model.dto.Attraction();
        a.setNo(5);
        a.setTitle("장소");
        when(attractionMapper.selectByNo(5)).thenReturn(a);
        when(attractionMapper.countPlanReferences(5)).thenReturn(1);

        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> service.deleteAttraction(admin(), 5)).getStatus());

        verify(attractionMapper, never()).delete(anyInt());
        verify(logService, never()).record(any(), any(), any(), any(), any());
    }
}
