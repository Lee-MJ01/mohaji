package com.ssafy.bu0305.room;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.room.dto.RoomMember;
import com.ssafy.bu0305.room.dto.RoomSummary;
import com.ssafy.bu0305.room.dto.TripRoom;

/** 여행방 매퍼 : 실제 로컬 MySQL(13_trip_room.sql 적용) 필요, 테스트 후 롤백 */
@SpringBootTest(properties = "enjoytrip.news.auto-crawl=false")
@Transactional
class TripRoomMapperTest {

    @Autowired
    TripRoomMapper mapper;
    @Autowired
    JdbcTemplate jdbc;

    private String roomId;

    @BeforeEach
    void setUp() {
        addMember("trm_owner", "방장");
        addMember("trm_a", "에이");
        addMember("trm_b", "비이");
        roomId = newRoom("trm_owner", "제주 여행");
        mapper.insertMember(member(roomId, "trm_owner", "OWNER", LocalDateTime.of(2026, 12, 1, 10, 0, 0, 0)));
    }

    private void addMember(String id, String name) {
        jdbc.update("INSERT INTO members (user_id, user_name, user_pw, email_id, email_domain) VALUES (?, ?, 'x', ?, 'test.com')",
                id, name, id);
    }

    private String newRoom(String ownerId, String title) {
        TripRoom room = new TripRoom();
        room.setRoomId(UUID.randomUUID().toString());
        room.setOwnerId(ownerId);
        room.setTitle(title);
        room.setInviteToken(UUID.randomUUID().toString().replace("-", ""));
        mapper.insertRoom(room);
        return room.getRoomId();
    }

    private RoomMember member(String roomId, String userId, String role, LocalDateTime joinedAt) {
        RoomMember m = new RoomMember();
        m.setRoomId(roomId);
        m.setUserId(userId);
        m.setRole(role);
        m.setJoinedAt(joinedAt);
        return m;
    }

    private void pause() {
        try {
            Thread.sleep(20);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Test
    void insertAndFindRoom_byIdAndToken() {
        TripRoom room = mapper.findRoom(roomId);
        assertEquals("제주 여행", room.getTitle());
        assertEquals("PLANNING", room.getStatus());
        assertNotNull(room.getActivityAt());
        assertEquals(roomId, mapper.findRoomByToken(room.getInviteToken()).getRoomId());
        assertNull(mapper.findRoomByToken("없는토큰"));
        assertEquals(roomId, mapper.findRoomForUpdate(roomId).getRoomId());
    }

    @Test
    void updateRoom_dynamicAndClearable() {
        TripRoom change = new TripRoom();
        change.setRoomId(roomId);
        change.setTitle("부산 여행");
        change.setDateWindowStart(LocalDate.of(2026, 12, 20));
        change.setDateWindowEnd(LocalDate.of(2026, 12, 31));
        change.setTripStart(LocalDate.of(2026, 12, 25));
        change.setTripEnd(LocalDate.of(2026, 12, 27));
        change.setBudgetPerPerson(300000);
        mapper.updateRoom(change, true, true, true);

        TripRoom room = mapper.findRoom(roomId);
        assertEquals("부산 여행", room.getTitle());
        assertEquals(LocalDate.of(2026, 12, 20), room.getDateWindowStart());
        assertEquals(LocalDate.of(2026, 12, 27), room.getTripEnd());
        assertEquals(300000, room.getBudgetPerPerson());

        // 제목만 바꾸고 나머지는 그대로
        TripRoom onlyTitle = new TripRoom();
        onlyTitle.setRoomId(roomId);
        onlyTitle.setTitle("제주 여행");
        mapper.updateRoom(onlyTitle, false, false, false);
        room = mapper.findRoom(roomId);
        assertEquals("제주 여행", room.getTitle());
        assertEquals(300000, room.getBudgetPerPerson());

        // 여행 날짜·예산 해제(NULL)
        TripRoom clear = new TripRoom();
        clear.setRoomId(roomId);
        mapper.updateRoom(clear, false, true, true);
        room = mapper.findRoom(roomId);
        assertNull(room.getTripStart());
        assertNull(room.getBudgetPerPerson());
        assertEquals(LocalDate.of(2026, 12, 20), room.getDateWindowStart());
    }

    @Test
    void tokenAndOwnerUpdates() {
        mapper.updateInviteToken(roomId, "새토큰abc");
        assertEquals(roomId, mapper.findRoomByToken("새토큰abc").getRoomId());

        mapper.insertMember(member(roomId, "trm_a", "EDITOR", LocalDateTime.of(2026, 12, 1, 10, 0, 1, 0)));
        mapper.updateOwner(roomId, "trm_a");
        mapper.updateRole(roomId, "trm_a", "OWNER");
        mapper.updateRole(roomId, "trm_owner", "EDITOR");
        assertEquals("trm_a", mapper.findRoom(roomId).getOwnerId());
        assertEquals("OWNER", mapper.findMember(roomId, "trm_a").getRole());
        assertEquals("EDITOR", mapper.findMember(roomId, "trm_owner").getRole());
    }

    @Test
    void membersCountsAndOrder() {
        mapper.insertMember(member(roomId, "trm_b", "EDITOR", LocalDateTime.of(2026, 12, 1, 10, 0, 0, 500_000_000)));
        mapper.insertMember(member(roomId, "trm_a", "EDITOR", LocalDateTime.of(2026, 12, 1, 10, 0, 0, 100_000_000)));

        List<RoomMember> members = mapper.listMembers(roomId);
        assertEquals(List.of("trm_owner", "trm_a", "trm_b"), members.stream().map(RoomMember::getUserId).toList());
        assertEquals("에이", members.get(1).getUserName());
        assertEquals(3, mapper.countMembers(roomId));
        assertEquals(1, mapper.countOwnedRooms("trm_owner"));
        assertEquals(List.of(roomId), mapper.listRoomIdsOwnedBy("trm_owner"));

        mapper.deleteMember(roomId, "trm_a");
        assertNull(mapper.findMember(roomId, "trm_a"));
        assertEquals(2, mapper.countMembers(roomId));
    }

    @Test
    void findEarliestOtherMember_usesMillisecondOrder() {
        // 같은 초 안에서 밀리초만 다르다
        mapper.insertMember(member(roomId, "trm_b", "EDITOR", LocalDateTime.of(2026, 12, 1, 10, 0, 5, 200_000_000)));
        mapper.insertMember(member(roomId, "trm_a", "EDITOR", LocalDateTime.of(2026, 12, 1, 10, 0, 5, 100_000_000)));

        assertEquals("trm_a", mapper.findEarliestOtherMember(roomId, "trm_owner").getUserId());
        assertEquals("trm_owner", mapper.findEarliestOtherMember(roomId, "trm_a").getUserId());
        mapper.deleteMember(roomId, "trm_a");
        mapper.deleteMember(roomId, "trm_b");
        assertNull(mapper.findEarliestOtherMember(roomId, "trm_owner"));
    }

    @Test
    void listMyRooms_hasNewsFollowsSeenAndActivity() {
        mapper.insertMember(member(roomId, "trm_a", "EDITOR", LocalDateTime.of(2026, 12, 1, 10, 0, 1, 0)));
        String second = newRoom("trm_a", "나중 방");
        mapper.insertMember(member(second, "trm_a", "OWNER", LocalDateTime.of(2026, 12, 1, 11, 0, 0, 0)));

        List<RoomSummary> rooms = mapper.listMyRooms("trm_a");
        assertEquals(2, rooms.size());
        RoomSummary mine = rooms.stream().filter(r -> r.getRoomId().equals(roomId)).findFirst().orElseThrow();
        assertEquals("EDITOR", mine.getRole());
        assertEquals(2, mine.getMemberCount());
        assertTrue(mine.isHasNews(), "한 번도 안 봤으면 새 소식");

        pause();
        mapper.touchLastSeen(roomId, "trm_a");
        assertFalse(find(mapper.listMyRooms("trm_a"), roomId).isHasNews());

        pause();
        mapper.touchActivity(roomId);
        assertTrue(find(mapper.listMyRooms("trm_a"), roomId).isHasNews());
    }

    @Test
    void listMyRooms_ordersByActivityDesc() {
        String later = newRoom("trm_owner", "최근 방");
        mapper.insertMember(member(later, "trm_owner", "OWNER", LocalDateTime.of(2026, 12, 1, 11, 0, 0, 0)));
        pause();
        mapper.touchActivity(later);
        assertEquals(later, mapper.listMyRooms("trm_owner").get(0).getRoomId());
        pause();
        mapper.touchActivity(roomId);
        assertEquals(roomId, mapper.listMyRooms("trm_owner").get(0).getRoomId());
    }

    private RoomSummary find(List<RoomSummary> list, String id) {
        return list.stream().filter(r -> r.getRoomId().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void deleteMember_account_setsMessageUserNull_andRemovesMembership() {
        mapper.insertMember(member(roomId, "trm_a", "EDITOR", LocalDateTime.of(2026, 12, 1, 10, 0, 1, 0)));
        jdbc.update("INSERT INTO room_messages (room_id, user_id, kind, content) VALUES (?, 'trm_a', 'USER', '안녕')", roomId);

        jdbc.update("DELETE FROM members WHERE user_id = 'trm_a'");

        assertNull(mapper.findMember(roomId, "trm_a"));
        assertNull(jdbc.queryForObject("SELECT user_id FROM room_messages WHERE room_id = ?", String.class, roomId));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM room_messages WHERE room_id = ?", Integer.class, roomId));
    }

    @Test
    void deleteRoom_cascadesChildren() {
        mapper.insertMember(member(roomId, "trm_a", "EDITOR", LocalDateTime.of(2026, 12, 1, 10, 0, 1, 0)));
        jdbc.update("INSERT INTO room_messages (room_id, user_id, kind, content) VALUES (?, 'trm_a', 'USER', '안녕')", roomId);
        jdbc.update("INSERT INTO room_available_dates (room_id, user_id, day) VALUES (?, 'trm_a', '2026-12-25')", roomId);
        jdbc.update("INSERT INTO room_tasks (room_id, title, assignee_id, created_by) VALUES (?, '예약', 'trm_a', 'trm_a')", roomId);
        Integer attractionNo = jdbc.queryForObject("SELECT no FROM attractions LIMIT 1", Integer.class);
        jdbc.update("INSERT INTO room_wishes (room_id, attraction_no, added_by) VALUES (?, ?, 'trm_a')", roomId, attractionNo);
        jdbc.update("INSERT INTO room_wish_likes (wish_id, user_id) SELECT wish_id, 'trm_a' FROM room_wishes WHERE room_id = ?", roomId);

        mapper.deleteRoom(roomId);

        assertNull(mapper.findRoom(roomId));
        for (String table : List.of("trip_room_members", "room_messages", "room_available_dates", "room_tasks", "room_wishes")) {
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE room_id = ?", Integer.class, roomId),
                    table);
        }
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM room_wish_likes WHERE user_id = 'trm_a'", Integer.class));
    }

    @Test
    void deleteOwnerAccount_isRestricted() {
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("DELETE FROM members WHERE user_id = 'trm_owner'"));
    }
}
