package com.ssafy.bu0305.model.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.MemberModifyRequest;
import com.ssafy.bu0305.model.mapper.BoardMapper;
import com.ssafy.bu0305.model.mapper.HotplaceMapper;
import com.ssafy.bu0305.model.mapper.MemberMapper;
import com.ssafy.bu0305.model.mapper.PlanMapper;
import com.ssafy.bu0305.room.RoomService;
import com.ssafy.bu0305.util.HashUtil;
import com.ssafy.bu0305.util.PasswordUtil;

/** 내 정보 수정 : 새 비밀번호를 정할 때 현재 비밀번호 확인 */
class MemberServiceImplTest {

    private static final String OLD_PW = "oldpass123";

    private final MemberMapper memberMapper = mock(MemberMapper.class);
    private MemberServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new MemberServiceImpl(memberMapper, mock(HotplaceMapper.class), mock(PlanMapper.class),
                mock(BoardMapper.class), mock(FileStorageService.class), mock(RoomService.class));
        Member current = new Member();
        current.setUserId("traveler1");
        current.setEmailId("a");
        current.setEmailDomain("b.com");
        when(memberMapper.selectById("traveler1")).thenReturn(current);
        when(memberMapper.selectPasswordHash("traveler1")).thenReturn(PasswordUtil.hash(OLD_PW));
    }

    @Test
    void 기존_비밀번호는_올바른_로그인_입구에서_성공했을_때만_BCrypt로_교체한다() {
        String legacy = HashUtil.sha256(OLD_PW);
        Member stored = memberMapper.selectById("traveler1");
        stored.setUserPw(legacy);
        assertNull(service.login("traveler1", OLD_PW, true));
        verify(memberMapper, never()).replacePassword(anyString(), anyString(), anyString());

        when(memberMapper.replacePassword(eq("traveler1"), eq(legacy), anyString())).thenReturn(1);
        Member loggedIn = service.login("traveler1", OLD_PW, false);
        assertEquals("traveler1", loggedIn.getUserId());
        assertNull(loggedIn.getUserPw());
        ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
        verify(memberMapper).replacePassword(eq("traveler1"), eq(legacy), hash.capture());
        assertTrue(hash.getValue().startsWith("$2"));
        assertTrue(PasswordUtil.matches(OLD_PW, hash.getValue()));
    }

    private static Member form(String newPw) {
        Member m = new Member();
        m.setUserId("traveler1");
        m.setUserName("여행자");
        m.setEmailId("a");
        m.setEmailDomain("b.com");
        m.setUserPw(newPw);
        return m;
    }

    @Test
    void newPasswordWithoutCurrent_is400() {
        ApiException e = assertThrows(ApiException.class, () -> service.modify(form("newpass123"), null));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        assertEquals("현재 비밀번호가 맞지 않아요.", e.getMessage());
        verify(memberMapper, never()).update(any());
    }

    @Test
    void newPasswordWithWrongCurrent_is400() {
        ApiException e = assertThrows(ApiException.class, () -> service.modify(form("newpass123"), "wrong-pass"));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        verify(memberMapper, never()).update(any());
    }

    @Test
    void newPasswordWithRightCurrent_changes() {
        Member m = form("newpass123");
        service.modify(m, OLD_PW);
        assertTrue(PasswordUtil.matches("newpass123", m.getUserPw()));
        verify(memberMapper).update(m);
    }

    @Test
    void emailChange_needsCurrentPassword() {
        Member m = form("");
        m.setEmailId("new");
        ApiException e = assertThrows(ApiException.class, () -> service.modify(m, null));
        assertEquals("현재 비밀번호가 맞지 않아요.", e.getMessage());
        verify(memberMapper, never()).countByEmail(anyString(), anyString());
        verify(memberMapper, never()).update(any());

        service.modify(m, OLD_PW);
        verify(memberMapper).update(m);
    }

    @Test
    void noNewPassword_doesNotNeedCurrent() {
        Member m = form("");
        service.modify(m, null);
        assertNull(m.getUserPw());
        verify(memberMapper).update(m);
    }

    @Test
    void requestJson_readsCurrentPw_andNeverWritesPasswords() throws Exception {
        ObjectMapper om = new ObjectMapper();
        MemberModifyRequest req = om.readValue("{\"userPw\":\"n1\",\"currentPw\":\"c1\",\"userName\":\"가\"}",
                MemberModifyRequest.class);
        assertEquals("c1", req.getCurrentPw());
        assertEquals("n1", req.getUserPw());
        String json = om.writeValueAsString(req);
        assertFalse(json.contains("currentPw") || json.contains("userPw"));
        assertTrue(json.contains("userName"));
    }
}
