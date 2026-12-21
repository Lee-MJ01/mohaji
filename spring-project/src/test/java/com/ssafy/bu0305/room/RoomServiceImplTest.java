package com.ssafy.bu0305.room;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.service.MemberService;
import com.ssafy.bu0305.room.dto.JoinPreview;
import com.ssafy.bu0305.room.dto.RoomMember;
import com.ssafy.bu0305.room.dto.RoomMessage;
import com.ssafy.bu0305.room.dto.RoomSnapshot;
import com.ssafy.bu0305.room.dto.TripRoom;
import com.ssafy.bu0305.room.event.RoomEvent;

/** 방·멤버·초대·탈퇴 서비스 (로컬 MySQL 필요, 테스트 후 롤백) */
@SpringBootTest(properties = "enjoytrip.news.auto-crawl=false")
@Transactional
@RecordApplicationEvents
class RoomServiceImplTest {

    @Autowired
    RoomService service;
    @Autowired
    RoomAccess access;
    @Autowired
    TripRoomMapper mapper;
    @Autowired
    MemberService memberService;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    ApplicationEvents events;

    @BeforeEach
    void setUp() {
        addMember("rs_owner", "방장");
        addMember("rs_a", "에이");
        addMember("rs_b", "비이");
        addMember("rs_c", "씨이");
    }

    private void addMember(String id, String name) {
        jdbc.update("INSERT INTO members (user_id, user_name, user_pw, email_id, email_domain) VALUES (?, ?, 'x', ?, 'test.com')",
                id, name, id);
    }

    private String newRoom() {
        return service.create("rs_owner", "제주 여행").room().getRoomId();
    }

    private String token(String roomId) {
        return mapper.findRoom(roomId).getInviteToken();
    }

    private ApiException fail(Runnable r) {
        return assertThrows(ApiException.class, r::run);
    }

    private List<String> eventTypes() {
        return events.stream(RoomEvent.class).map(RoomEvent::type).collect(Collectors.toList());
    }

    private List<String> systemTexts(String roomId) {
        return mapper.listMessages(roomId, null, 100).stream().filter(m -> "SYSTEM".equals(m.getKind()))
                .map(RoomMessage::getContent).collect(Collectors.toList());
    }

    // ---------- 만들기 ----------

    @Test
    void create_ownerIsMember() {
        RoomSnapshot snap = service.create("rs_owner", "  제주 여행  ");
        assertEquals("제주 여행", snap.room().getTitle());
        assertEquals("OWNER", snap.me().role());
        assertEquals(1, snap.members().size());
        assertEquals("rs_owner", snap.members().get(0).userId());
        assertEquals(43, snap.inviteToken().length());
        assertEquals("PLANNING", snap.room().getStatus());
    }

    @Test
    void create_invalidTitle_badRequest() {
        assertEquals(HttpStatus.BAD_REQUEST, fail(() -> service.create("rs_owner", "   ")).getStatus());
        assertEquals("방 이름은 1~40자로 써 주세요.", fail(() -> service.create("rs_owner", "가".repeat(41))).getMessage());
        service.create("rs_owner", "가".repeat(40)); // 경계
    }

    @Test
    void create_21stOwnedRoom_conflict() {
        for (int i = 0; i < 20; i++) {
            service.create("rs_owner", "방" + i);
        }
        ApiException e = fail(() -> service.create("rs_owner", "스물한 번째"));
        assertEquals(HttpStatus.CONFLICT, e.getStatus());
        assertEquals("방은 20개까지 만들 수 있어요.", e.getMessage());
    }

    @Test
    void inviteToken_isUniqueAndUrlSafe() {
        String a = token(newRoom());
        String b = token(newRoom());
        assertNotEquals(a, b);
        assertTrue(a.matches("[A-Za-z0-9_-]{43}"));
    }

    // ---------- 스냅샷·권한 ----------

    @Test
    void snapshot_nonMember_forbiddenSameMessageAsMissing() {
        String roomId = newRoom();
        ApiException notMember = fail(() -> service.snapshot(roomId, "rs_a"));
        ApiException missing = fail(() -> service.snapshot("00000000-0000-0000-0000-000000000000", "rs_a"));
        assertEquals(HttpStatus.FORBIDDEN, notMember.getStatus());
        assertEquals("들어갈 수 없는 방이에요.", notMember.getMessage());
        assertEquals(notMember.getMessage(), missing.getMessage());
        assertEquals(notMember.getStatus(), missing.getStatus());
    }

    @Test
    void snapshot_updatesLastSeen_andHasMembersMessages() {
        String roomId = newRoom();
        service.join(token(roomId), "rs_a");
        assertNull(mapper.findMember(roomId, "rs_owner").getLastSeenAt());
        RoomSnapshot snap = service.snapshot(roomId, "rs_owner");
        assertNotNull(mapper.findMember(roomId, "rs_owner").getLastSeenAt());
        assertEquals(2, snap.members().size());
        assertFalse(snap.members().get(0).online());
        assertTrue(snap.viewing().isEmpty());
        assertEquals(1, snap.messages().size()); // 입장 시스템 메시지
        assertFalse(snap.hasMoreMessages());
        assertEquals(token(roomId), snap.inviteToken());
    }

    @Test
    void myRooms_listsJoinedRooms() {
        String roomId = newRoom();
        assertEquals(1, service.myRooms("rs_owner").size());
        assertEquals(0, service.myRooms("rs_a").size());
        service.join(token(roomId), "rs_a");
        assertEquals(roomId, service.myRooms("rs_a").get(0).getRoomId());
    }

    // ---------- 이름·삭제·초대 ----------

    @Test
    void rename_managerOnly_andEventAndSystemMessage() {
        String roomId = newRoom();
        service.join(token(roomId), "rs_a");
        ApiException e = fail(() -> service.rename(roomId, "rs_a", "바꾼 이름"));
        assertEquals("방장이나 공동 방장만 할 수 있어요.", e.getMessage());

        service.rename(roomId, "rs_owner", "부산 여행");
        assertEquals("부산 여행", mapper.findRoom(roomId).getTitle());
        assertTrue(eventTypes().contains("ROOM_UPDATED"));
        assertTrue(systemTexts(roomId).stream().anyMatch(t -> t.contains("부산 여행")));
    }

    @Test
    void delete_ownerOnly_publishesRoomDeleted() {
        String roomId = newRoom();
        service.join(token(roomId), "rs_a");
        assertEquals("방장만 할 수 있어요.", fail(() -> service.delete(roomId, "rs_a")).getMessage());
        service.delete(roomId, "rs_owner");
        assertNull(mapper.findRoom(roomId));
        assertTrue(eventTypes().contains("ROOM_DELETED"));
    }

    @Test
    void resetInviteToken_managerOnly_invalidatesOld() {
        String roomId = newRoom();
        String old = token(roomId);
        service.join(old, "rs_a");
        assertEquals("방장이나 공동 방장만 할 수 있어요.", fail(() -> service.resetInviteToken(roomId, "rs_a")).getMessage());
        String fresh = service.resetInviteToken(roomId, "rs_owner");
        assertNotEquals(old, fresh);
        assertEquals(fresh, token(roomId));
        assertTrue(eventTypes().contains("INVITE_RESET"));
    }

    // ---------- 초대·입장 ----------

    @Test
    void join_addsEditorAndSystemMessageAndEvent() {
        String roomId = newRoom();
        String joined = service.join(token(roomId), "rs_a");
        assertEquals(roomId, joined);
        assertEquals("EDITOR", mapper.findMember(roomId, "rs_a").getRole());
        assertEquals(List.of("에이님이 들어왔어요"), systemTexts(roomId));
        assertTrue(eventTypes().contains("MEMBER_JOINED"));
        assertTrue(eventTypes().contains("CHAT"));
    }

    @Test
    void join_full_conflict() {
        String roomId = newRoom();
        for (int i = 1; i < 20; i++) {
            addMember("rs_f" + i, "친구" + i);
            RoomMember m = new RoomMember();
            m.setRoomId(roomId);
            m.setUserId("rs_f" + i);
            m.setRole("EDITOR");
            mapper.insertMember(m);
        }
        assertEquals(20, mapper.countMembers(roomId));
        ApiException e = fail(() -> service.join(token(roomId), "rs_a"));
        assertEquals(HttpStatus.CONFLICT, e.getStatus());
        assertEquals("방이 꽉 찼어요.", e.getMessage());
        assertEquals(20, mapper.countMembers(roomId));
    }

    @Test
    void join_alreadyMember_returnsRoomId() {
        String roomId = newRoom();
        assertEquals(roomId, service.join(token(roomId), "rs_owner"));
        service.join(token(roomId), "rs_a");
        assertEquals(roomId, service.join(token(roomId), "rs_a"));
        assertEquals(2, mapper.countMembers(roomId));
        assertEquals(1, systemTexts(roomId).size()); // 두 번째 입장은 메시지 없음
    }

    @Test
    void join_oldTokenAfterReset_forbidden() {
        String roomId = newRoom();
        String old = token(roomId);
        service.resetInviteToken(roomId, "rs_owner");
        ApiException e = fail(() -> service.join(old, "rs_a"));
        assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
        assertEquals("초대 링크가 바뀌었거나 없는 방이에요.", e.getMessage());
        assertFalse(e.getMessage().contains(old));
    }

    @Test
    void preview_hidesRoomIdForNonMember() {
        String roomId = newRoom();
        JoinPreview forOutsider = service.preview(token(roomId), "rs_a");
        assertEquals("제주 여행", forOutsider.title());
        assertEquals("방장", forOutsider.ownerName());
        assertEquals(1, forOutsider.memberCount());
        assertFalse(forOutsider.full());
        assertFalse(forOutsider.alreadyMember());
        assertNull(forOutsider.roomId());

        JoinPreview forMember = service.preview(token(roomId), "rs_owner");
        assertTrue(forMember.alreadyMember());
        assertEquals(roomId, forMember.roomId());

        assertEquals("초대 링크가 바뀌었거나 없는 방이에요.", fail(() -> service.preview("nope", "rs_a")).getMessage());
    }

    @Test
    void preview_nullUserId_returnsGuestPreview() {
        String roomId = newRoom();
        JoinPreview forGuest = service.preview(token(roomId), null);
        assertEquals("제주 여행", forGuest.title());
        assertEquals("방장", forGuest.ownerName());
        assertEquals(1, forGuest.memberCount());
        assertFalse(forGuest.full());
        assertFalse(forGuest.alreadyMember());
        assertNull(forGuest.roomId());

        ApiException e = fail(() -> service.preview("nope", null));
        assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
        assertEquals("초대 링크가 바뀌었거나 없는 방이에요.", e.getMessage());
    }

    // ---------- 나가기·내보내기·방장 넘기기 ----------

    @Test
    void leave_ownerWithOthers_badRequest() {
        String roomId = newRoom();
        service.join(token(roomId), "rs_a");
        ApiException e = fail(() -> service.removeMember(roomId, "rs_owner", "rs_owner"));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        assertEquals("방장은 방장을 넘긴 뒤 나갈 수 있어요.", e.getMessage());
    }

    @Test
    void leave_ownerAlone_deletesRoom() {
        String roomId = newRoom();
        service.removeMember(roomId, "rs_owner", "rs_owner");
        assertNull(mapper.findRoom(roomId));
        assertTrue(eventTypes().contains("ROOM_DELETED"));
    }

    @Test
    void leave_editor_removesAndAnnounces() {
        String roomId = newRoom();
        service.join(token(roomId), "rs_a");
        service.removeMember(roomId, "rs_a", "rs_a");
        assertNull(mapper.findMember(roomId, "rs_a"));
        assertTrue(eventTypes().contains("MEMBER_LEFT"));
        assertTrue(systemTexts(roomId).contains("에이님이 나갔어요"));
        // 나간 뒤에는 들어갈 수 없다
        assertEquals("들어갈 수 없는 방이에요.", fail(() -> service.snapshot(roomId, "rs_a")).getMessage());
    }

    @Test
    void kick_byEditor_forbidden() {
        String roomId = newRoom();
        service.join(token(roomId), "rs_a");
        service.join(token(roomId), "rs_b");
        ApiException e = fail(() -> service.removeMember(roomId, "rs_a", "rs_b"));
        assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
        assertEquals("방장이나 공동 방장만 할 수 있어요.", e.getMessage());
    }

    @Test
    void coManager_canRenameResetAndKickEditor_butNotOwnerOrOtherManager() {
        String roomId = newRoom();
        service.join(token(roomId), "rs_a");
        service.join(token(roomId), "rs_b");
        service.join(token(roomId), "rs_c");
        mapper.updateRole(roomId, "rs_a", "MANAGER");
        mapper.updateRole(roomId, "rs_b", "MANAGER");

        service.rename(roomId, "rs_a", "공동 방장이 바꿈");
        assertEquals("공동 방장이 바꿈", mapper.findRoom(roomId).getTitle());
        service.resetInviteToken(roomId, "rs_a");

        assertEquals("방장만 할 수 있어요.", fail(() -> service.removeMember(roomId, "rs_a", "rs_owner")).getMessage());
        assertEquals("방장만 할 수 있어요.", fail(() -> service.removeMember(roomId, "rs_a", "rs_b")).getMessage());
        service.removeMember(roomId, "rs_a", "rs_c");
        assertNull(mapper.findMember(roomId, "rs_c"));

        // 삭제·방장 넘기기는 방장만
        assertEquals("방장만 할 수 있어요.", fail(() -> service.delete(roomId, "rs_a")).getMessage());
        assertEquals("방장만 할 수 있어요.", fail(() -> service.transferOwner(roomId, "rs_a", "rs_b")).getMessage());
    }

    @Test
    void kick_nonMemberTarget_notFound() {
        String roomId = newRoom();
        assertEquals(HttpStatus.NOT_FOUND, fail(() -> service.removeMember(roomId, "rs_owner", "rs_b")).getStatus());
    }

    @Test
    void kick_removesDatesAndLikes_keepsMessages() {
        String roomId = newRoom();
        service.join(token(roomId), "rs_a");
        int attraction = jdbc.queryForObject("SELECT no FROM attractions LIMIT 1", Integer.class);
        jdbc.update("INSERT INTO room_available_dates (room_id, user_id, day) VALUES (?, 'rs_a', '2027-01-05')", roomId);
        jdbc.update("INSERT INTO room_wishes (room_id, attraction_no, added_by) VALUES (?, ?, 'rs_a')", roomId, attraction);
        int wishId = jdbc.queryForObject("SELECT wish_id FROM room_wishes WHERE room_id = ?", Integer.class, roomId);
        jdbc.update("INSERT INTO room_wish_likes (wish_id, user_id) VALUES (?, 'rs_a')", wishId);
        jdbc.update("INSERT INTO room_wish_likes (wish_id, user_id) VALUES (?, 'rs_owner')", wishId);
        jdbc.update("INSERT INTO room_tasks (room_id, title, assignee_id, created_by) VALUES (?, '숙소 예약', 'rs_a', 'rs_a')", roomId);
        jdbc.update("INSERT INTO room_messages (room_id, user_id, kind, content) VALUES (?, 'rs_a', 'USER', '안녕')", roomId);

        service.removeMember(roomId, "rs_owner", "rs_a");

        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM room_available_dates WHERE room_id = ?", Integer.class, roomId));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM room_wish_likes WHERE wish_id = ?", Integer.class, wishId));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM room_wishes WHERE room_id = ?", Integer.class, roomId));
        assertNull(jdbc.queryForObject("SELECT assignee_id FROM room_tasks WHERE room_id = ?", String.class, roomId));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM room_tasks WHERE room_id = ?", Integer.class, roomId));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM room_messages WHERE room_id = ? AND user_id = 'rs_a'", Integer.class, roomId));
        assertTrue(eventTypes().contains("MEMBER_KICKED"));
        assertTrue(systemTexts(roomId).contains("에이님을 내보냈어요"));
    }

    @Test
    void transferOwner_swapsRoles() {
        String roomId = newRoom();
        service.join(token(roomId), "rs_a");
        service.transferOwner(roomId, "rs_owner", "rs_a");
        assertEquals("rs_a", mapper.findRoom(roomId).getOwnerId());
        assertEquals("OWNER", mapper.findMember(roomId, "rs_a").getRole());
        assertEquals("EDITOR", mapper.findMember(roomId, "rs_owner").getRole());
        assertTrue(eventTypes().contains("OWNER_CHANGED"));
        assertTrue(systemTexts(roomId).contains("방장이 에이님으로 바뀌었어요"));
        // 이제 예전 방장은 방장 전용 동작 불가, 나갈 수 있다
        assertEquals("방장이나 공동 방장만 할 수 있어요.", fail(() -> service.rename(roomId, "rs_owner", "x")).getMessage());
        service.removeMember(roomId, "rs_owner", "rs_owner");
    }

    @Test
    void transferOwner_rules() {
        String roomId = newRoom();
        service.join(token(roomId), "rs_a");
        assertEquals("방장만 할 수 있어요.", fail(() -> service.transferOwner(roomId, "rs_a", "rs_a")).getMessage());
        assertEquals(HttpStatus.BAD_REQUEST, fail(() -> service.transferOwner(roomId, "rs_owner", "rs_b")).getStatus());
        assertEquals(HttpStatus.BAD_REQUEST, fail(() -> service.transferOwner(roomId, "rs_owner", "rs_owner")).getStatus());
    }

    @Test
    void requirePlanning_confirmedRoom_conflict() {
        TripRoom room = new TripRoom();
        room.setStatus("CONFIRMED");
        assertEquals("확정된 방이라 바꿀 수 없어요.", fail(() -> access.requirePlanning(room)).getMessage());
        room.setStatus("PLANNING");
        assertEquals(room, access.requirePlanning(room));
    }

    // ---------- 회원 탈퇴 ----------

    @Test
    void withdraw_ownerHandsOverToEarliest() {
        String roomId = newRoom();
        // 들어온 순서를 분명히 하려고 시각을 직접 지정
        insertMember(roomId, "rs_b", LocalDateTime.of(2030, 1, 1, 10, 0, 0, 2_000_000));
        insertMember(roomId, "rs_a", LocalDateTime.of(2030, 1, 1, 10, 0, 0, 1_000_000));

        memberService.withdraw("rs_owner");

        assertEquals("rs_a", mapper.findRoom(roomId).getOwnerId());
        assertEquals("OWNER", mapper.findMember(roomId, "rs_a").getRole());
        assertNull(mapper.findMember(roomId, "rs_owner"));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM members WHERE user_id = 'rs_owner'", Integer.class));
        assertTrue(eventTypes().contains("OWNER_CHANGED"));
        assertTrue(systemTexts(roomId).contains("방장이 에이님으로 바뀌었어요"));
    }

    @Test
    void withdraw_ownerAlone_deletesRoom() {
        String roomId = newRoom();
        memberService.withdraw("rs_owner");
        assertNull(mapper.findRoom(roomId));
        assertTrue(eventTypes().contains("ROOM_DELETED"));
    }

    @Test
    void withdraw_editor_leavesRoom() {
        String roomId = newRoom();
        service.join(token(roomId), "rs_a");
        memberService.withdraw("rs_a");
        assertEquals(1, mapper.countMembers(roomId));
        assertTrue(eventTypes().contains("MEMBER_LEFT"));
    }

    @Test
    void withdraw_messagesShowNullUser() {
        String roomId = newRoom();
        service.join(token(roomId), "rs_a");
        jdbc.update("INSERT INTO room_messages (room_id, user_id, kind, content) VALUES (?, 'rs_a', 'USER', '안녕')", roomId);
        memberService.withdraw("rs_a");
        RoomMessage hello = mapper.listMessages(roomId, null, 100).stream()
                .filter(m -> "안녕".equals(m.getContent())).findFirst().orElseThrow();
        assertNull(hello.getUserId());
        assertNull(hello.getUserName());
        assertEquals("USER", hello.getKind());
    }

    private void insertMember(String roomId, String userId, LocalDateTime joinedAt) {
        RoomMember m = new RoomMember();
        m.setRoomId(roomId);
        m.setUserId(userId);
        m.setRole("EDITOR");
        m.setJoinedAt(joinedAt);
        mapper.insertMember(m);
    }
}
