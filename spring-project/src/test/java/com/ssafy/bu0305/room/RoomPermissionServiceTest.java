package com.ssafy.bu0305.room;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.room.dto.RoomMember;
import com.ssafy.bu0305.room.dto.RoomPermissionRequest;
import com.ssafy.bu0305.room.dto.TripRoom;
import com.ssafy.bu0305.room.event.RoomEventPublisher;

class RoomPermissionServiceTest {

    TripRoomMapper mapper = mock(TripRoomMapper.class);
    RoomEventPublisher publisher = mock(RoomEventPublisher.class);
    RoomChatService chat = mock(RoomChatService.class);
    RoomAccess access = new RoomAccess(mapper);

    AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-08T10:00:00Z"));
    Clock mutableClock = new Clock() {
        @Override
        public ZoneId getZone() {
            return ZoneId.of("Asia/Seoul");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now.get();
        }
    };

    RoomPermissionServiceImpl service;
    RoomPlanServiceImpl planService;

    TripRoom room;
    RoomMember owner;
    RoomMember manager;
    RoomMember editor;

    @BeforeEach
    void setUp() {
        service = new RoomPermissionServiceImpl(mapper, access, publisher, chat, mutableClock);
        planService = new RoomPlanServiceImpl(mapper, access, publisher, chat, mutableClock);

        room = new TripRoom();
        room.setRoomId("r1");
        room.setOwnerId("u_owner");
        room.setStatus("PLANNING");
        room.setTitle("제주 여행");

        owner = member("u_owner", "민준", "OWNER");
        manager = member("u_mgr", "지수", "MANAGER");
        editor = member("u_ed", "서연", "EDITOR");

        when(mapper.findRoom("r1")).thenReturn(room);
        when(mapper.findRoomForUpdate("r1")).thenReturn(room);
        when(mapper.findMember("r1", "u_owner")).thenReturn(owner);
        when(mapper.findMember("r1", "u_mgr")).thenReturn(manager);
        when(mapper.findMember("r1", "u_ed")).thenReturn(editor);
        when(mapper.findMember("r1", "u_out")).thenReturn(null);
    }

    private static RoomMember member(String id, String name, String role) {
        RoomMember m = new RoomMember();
        m.setRoomId("r1");
        m.setUserId(id);
        m.setUserName(name);
        m.setRole(role);
        return m;
    }

    @Test
    void requireManager_allowsOwnerAndManager_rejectsEditorAndNonMember() {
        assertEquals(room, access.requireManager("r1", "u_owner"));
        assertEquals(room, access.requireManager("r1", "u_mgr"));

        ApiException edEx = assertThrows(ApiException.class, () -> access.requireManager("r1", "u_ed"));
        assertEquals(HttpStatus.FORBIDDEN, edEx.getStatus());
        assertEquals("방장이나 공동 방장만 할 수 있어요.", edEx.getMessage());

        ApiException outEx = assertThrows(ApiException.class, () -> access.requireManager("r1", "u_out"));
        assertEquals(HttpStatus.FORBIDDEN, outEx.getStatus());
        assertEquals("들어갈 수 없는 방이에요.", outEx.getMessage());
    }

    @Test
    void requireOwner_stillRejectsManager() {
        // 방장 넘기기·내보내기·방 삭제·확정은 공동 방장도 못 한다
        ApiException mgrEx = assertThrows(ApiException.class, () -> access.requireOwner("r1", "u_mgr"));
        assertEquals(HttpStatus.FORBIDDEN, mgrEx.getStatus());
        assertEquals("방장만 할 수 있어요.", mgrEx.getMessage());
    }

    @Test
    void budgetAndDates_managerAllowed_editorForbidden() {
        Map<String, Object> budgetRes = planService.setBudget("r1", "u_mgr", 300_000);
        assertEquals(300_000, budgetRes.get("budgetPerPerson"));
        verify(chat).system(eq("r1"), contains("30만 원"));

        LocalDate start = LocalDate.now(mutableClock).plusDays(1);
        planService.setDateWindow("r1", "u_mgr", start, start.plusDays(5));
        planService.setTripDates("r1", "u_mgr", start, start.plusDays(2));

        ApiException budgetEd = assertThrows(ApiException.class, () -> planService.setBudget("r1", "u_ed", 300_000));
        assertEquals(HttpStatus.FORBIDDEN, budgetEd.getStatus());
        assertEquals("방장이나 공동 방장만 할 수 있어요.", budgetEd.getMessage());

        ApiException winEd = assertThrows(ApiException.class,
                () -> planService.setDateWindow("r1", "u_ed", start, start.plusDays(5)));
        assertEquals(HttpStatus.FORBIDDEN, winEd.getStatus());

        ApiException tripEd = assertThrows(ApiException.class,
                () -> planService.setTripDates("r1", "u_ed", start, start.plusDays(2)));
        assertEquals(HttpStatus.FORBIDDEN, tripEd.getStatus());
    }

    @Test
    void requestPermission_createsAndPreventsDuplicate409() {
        doAnswer(inv -> {
            RoomPermissionRequest r = inv.getArgument(0);
            r.setRequestId(10L);
            return 1;
        }).when(mapper).insertPermissionRequest(any());
        RoomPermissionRequest saved = new RoomPermissionRequest();
        saved.setRequestId(10L);
        saved.setRoomId("r1");
        saved.setUserId("u_ed");
        saved.setUserName("서연");
        saved.setStatus("PENDING");
        when(mapper.findPermissionRequest(10L)).thenReturn(saved);

        RoomPermissionRequest res = service.requestPermission("r1", "u_ed");
        assertEquals(10L, res.getRequestId());
        assertEquals("PENDING", res.getStatus());
        verify(publisher).publish(eq("PERMISSION_REQUESTED"), eq("r1"), any(), any());
        verify(chat).system("r1", "🙋 서연님이 날짜·예산을 정할 권한을 요청했어요.");

        // 이미 PENDING 있으면 409
        when(mapper.findPendingPermissionRequest("r1", "u_ed")).thenReturn(saved);
        ApiException dup = assertThrows(ApiException.class, () -> service.requestPermission("r1", "u_ed"));
        assertEquals(HttpStatus.CONFLICT, dup.getStatus());
        assertEquals("이미 요청했어요. 방장의 답을 기다려 주세요.", dup.getMessage());

        // 이미 MANAGER/OWNER 는 400
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ApiException.class, () -> service.requestPermission("r1", "u_mgr")).getStatus());
    }

    @Test
    void approveAndRejectAndRevokeManager() {
        RoomPermissionRequest req = new RoomPermissionRequest();
        req.setRequestId(20L);
        req.setRoomId("r1");
        req.setUserId("u_ed");
        req.setUserName("서연");
        req.setStatus("PENDING");
        when(mapper.findPermissionRequest(20L)).thenReturn(req);

        // 일반 멤버가 승인 시도 → 403 (공동 방장은 방장과 같은 권한이라 승인할 수 있다)
        assertEquals(HttpStatus.FORBIDDEN,
                assertThrows(ApiException.class, () -> service.approveRequest("r1", "u_ed", 20L)).getStatus());

        Map<String, Object> approved = service.approveRequest("r1", "u_owner", 20L);
        assertEquals("MANAGER", approved.get("role"));
        verify(mapper).decidePermissionRequest(20L, "APPROVED");
        verify(mapper).updateRole("r1", "u_ed", "MANAGER");
        verify(publisher).publish(eq("ROLE_CHANGED"), eq("r1"), any(), any());
        verify(publisher).publish(eq("PERMISSION_DECIDED"), eq("r1"), any(), any());
        verify(chat).system("r1", "✅ 서연님이 공동 방장이 됐어요. 이제 날짜·예산을 정할 수 있어요.");

        // 거절 테스트
        RoomPermissionRequest req2 = new RoomPermissionRequest();
        req2.setRequestId(21L);
        req2.setRoomId("r1");
        req2.setUserId("u_ed");
        req2.setUserName("서연");
        req2.setStatus("PENDING");
        when(mapper.findPermissionRequest(21L)).thenReturn(req2);

        service.rejectRequest("r1", "u_owner", 21L);
        verify(mapper).decidePermissionRequest(21L, "REJECTED");
        verify(chat).system("r1", "서연님의 권한 요청을 방장이 정중히 넘겼어요.");

        // 공동 방장 해제
        Map<String, Object> revoked = service.revokeManager("r1", "u_owner", "u_mgr");
        assertEquals("EDITOR", revoked.get("role"));
        verify(mapper).updateRole("r1", "u_mgr", "EDITOR");
    }

    @Test
    void managerCanApproveRejectAndList() {
        RoomPermissionRequest req = new RoomPermissionRequest();
        req.setRequestId(30L);
        req.setRoomId("r1");
        req.setUserId("u_ed");
        req.setUserName("서연");
        req.setStatus("PENDING");
        when(mapper.findPermissionRequest(30L)).thenReturn(req);

        service.listPendingRequests("r1", "u_mgr");
        service.rejectRequest("r1", "u_mgr", 30L);
        verify(mapper).decidePermissionRequest(30L, "REJECTED");
        assertEquals(HttpStatus.FORBIDDEN,
                assertThrows(ApiException.class, () -> service.listPendingRequests("r1", "u_ed")).getStatus());
        // 공동 방장 해제는 방장만
        assertEquals(HttpStatus.FORBIDDEN,
                assertThrows(ApiException.class, () -> service.revokeManager("r1", "u_mgr", "u_mgr")).getStatus());
    }

    @Test
    void appointManager_ownerPromotesEditor_andAutoApprovesPendingRequest() {
        RoomPermissionRequest pending = new RoomPermissionRequest();
        pending.setRequestId(40L);
        pending.setRoomId("r1");
        pending.setUserId("u_ed");
        pending.setStatus("PENDING");
        when(mapper.findPendingPermissionRequest("r1", "u_ed")).thenReturn(pending);

        Map<String, Object> res = service.appointManager("r1", "u_owner", "u_ed");
        assertEquals("MANAGER", res.get("role"));
        verify(mapper).updateRole("r1", "u_ed", "MANAGER");
        verify(mapper).decidePermissionRequest(40L, "APPROVED");
        verify(publisher).publish(eq("ROLE_CHANGED"), eq("r1"), any(), any());
        verify(publisher).publish(eq("PERMISSION_DECIDED"), eq("r1"), any(), any());
        verify(chat).system("r1", "✅ 서연님이 공동 방장이 됐어요.");
    }

    @Test
    void appointManager_withoutPending_managerMayAppoint_noDecision() {
        service.appointManager("r1", "u_mgr", "u_ed");
        verify(mapper).updateRole("r1", "u_ed", "MANAGER");
        verify(mapper, never()).decidePermissionRequest(org.mockito.ArgumentMatchers.anyLong(), any());
    }

    @Test
    void appointManager_rejectsInvalidTargets() {
        // 권한 없는 사람
        assertEquals(HttpStatus.FORBIDDEN,
                assertThrows(ApiException.class, () -> service.appointManager("r1", "u_ed", "u_ed")).getStatus());
        // 이미 공동 방장 → 409
        assertEquals(HttpStatus.CONFLICT,
                assertThrows(ApiException.class, () -> service.appointManager("r1", "u_owner", "u_mgr")).getStatus());
        // 자기 자신·방장 → 400
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ApiException.class, () -> service.appointManager("r1", "u_mgr", "u_mgr")).getStatus());
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ApiException.class, () -> service.appointManager("r1", "u_mgr", "u_owner")).getStatus());
        // 방 멤버가 아님 → 404
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ApiException.class, () -> service.appointManager("r1", "u_owner", "u_out")).getStatus());
        verify(mapper, never()).updateRole(any(), any(), eq("MANAGER"));
    }

    @Test
    void nudge_owner400_and30MinCooldown429() {
        // 방장은 400
        ApiException ownerEx = assertThrows(ApiException.class, () -> service.nudge("r1", "u_owner", "DATES"));
        assertEquals(HttpStatus.BAD_REQUEST, ownerEx.getStatus());

        // 첫 재촉 통과
        service.nudge("r1", "u_ed", "DATES");
        verify(chat).system("r1", "🔔 서연님이 여행 날짜를 정해 달라고 재촉했어요 ⏰");

        // 같은 topic 29분 뒤 → 429 (남은 분 안내 포함) + 남은 쿨다운 초 조회
        now.set(now.get().plusSeconds(29 * 60));
        Map<String, Long> cd = service.nudgeCooldowns("r1", "u_ed");
        assertEquals(60L, cd.get("DATES"));
        ApiException tooSoon = assertThrows(ApiException.class, () -> service.nudge("r1", "u_ed", "DATES"));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, tooSoon.getStatus());
        assertEquals("조금 전에 재촉했어요. 약 1분 뒤에 다시 눌러 주세요.", tooSoon.getMessage());

        // 다른 topic 은 허용
        service.nudge("r1", "u_ed", "BUDGET");
        verify(chat).system("r1", "🔔 서연님이 1인 예산을 정해 달라고 재촉했어요 💰");

        // 30분 지나면 같은 topic 다시 허용
        now.set(now.get().plusSeconds(61));
        service.nudge("r1", "u_ed", "DATES");
        verify(chat, never()).system(eq("r1"), contains("잘못"));
        assertTrue(true);
    }
}
