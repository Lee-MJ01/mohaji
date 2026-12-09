package com.ssafy.bu0305.room;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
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
import com.ssafy.bu0305.room.dto.RoomTask;
import com.ssafy.bu0305.room.dto.RoomWish;
import com.ssafy.bu0305.room.dto.TaskBatchResult;
import com.ssafy.bu0305.room.dto.TaskRequest;
import com.ssafy.bu0305.room.event.RoomEvent;

/** 찜·할 일 서비스 (로컬 MySQL 필요, 테스트 후 롤백) */
@SpringBootTest(properties = "enjoytrip.news.auto-crawl=false")
@Transactional
@RecordApplicationEvents
class RoomBoardServiceImplTest {

    @Autowired
    RoomBoardService board;
    @Autowired
    RoomService rooms;
    @Autowired
    TripRoomMapper mapper;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    ApplicationEvents events;

    String roomId;
    String otherRoomId;
    List<Integer> places;

    @BeforeEach
    void setUp() {
        addMember("rb_owner", "방장");
        addMember("rb_a", "에이");
        addMember("rb_out", "남");
        roomId = rooms.create("rb_owner", "제주 여행").room().getRoomId();
        rooms.join(mapper.findRoom(roomId).getInviteToken(), "rb_a");
        otherRoomId = rooms.create("rb_out", "다른 방").room().getRoomId();
        places = jdbc.queryForList("SELECT no FROM attractions ORDER BY no LIMIT 101", Integer.class);
    }

    private void addMember(String id, String name) {
        jdbc.update("INSERT INTO members (user_id, user_name, user_pw, email_id, email_domain) VALUES (?, ?, 'x', ?, 'test.com')",
                id, name, id);
    }

    private ApiException fail(Runnable r) {
        return assertThrows(ApiException.class, r::run);
    }

    private List<RoomEvent> events(String type) {
        return events.stream(RoomEvent.class).filter(e -> type.equals(e.type())).collect(Collectors.toList());
    }

    // ---------- 찜 ----------

    @Test
    void addWish_savesAndPublishesWithLikedByMeFalse() {
        RoomWish w = board.addWish(roomId, "rb_a", places.get(0), "  꼭 가요  ");
        assertEquals("꼭 가요", w.getMemo());
        assertEquals("rb_a", w.getAddedBy());
        assertEquals("에이", w.getAddedByName());
        assertNotNull(w.getTitle());
        assertEquals(0, w.getLikeCount());

        List<RoomEvent> evs = events("WISH_ADDED");
        assertEquals(1, evs.size());
        Map<?, ?> payload = (Map<?, ?>) evs.get(0).payload();
        RoomWish inEvent = (RoomWish) payload.get("wish");
        assertEquals(w.getWishId(), inEvent.getWishId());
        assertFalse(inEvent.isLikedByMe());
        assertEquals(1, mapper.listWishes(roomId, "rb_a").size());
    }

    @Test
    void addWish_duplicate_conflict() {
        board.addWish(roomId, "rb_owner", places.get(0), null);
        ApiException e = fail(() -> board.addWish(roomId, "rb_a", places.get(0), null));
        assertEquals(HttpStatus.CONFLICT, e.getStatus());
        assertEquals("이미 찜한 장소예요.", e.getMessage());
        // 다른 방에는 같은 장소를 찜할 수 있다
        board.addWish(otherRoomId, "rb_out", places.get(0), null);
    }

    @Test
    void addWish_unknownAttraction_notFound() {
        ApiException e = fail(() -> board.addWish(roomId, "rb_a", -5, null));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatus());
        assertEquals("관광지를 찾을 수 없어요.", e.getMessage());
        assertEquals(HttpStatus.BAD_REQUEST, fail(() -> board.addWish(roomId, "rb_a", null, null)).getStatus());
    }

    @Test
    void addWish_memoLength_100ok_101bad() {
        board.addWish(roomId, "rb_a", places.get(0), "가".repeat(100));
        assertEquals(HttpStatus.BAD_REQUEST,
                fail(() -> board.addWish(roomId, "rb_a", places.get(1), "가".repeat(101))).getStatus());
    }

    @Test
    void addWish_limit100_conflict() {
        assertEquals(101, places.size(), "테스트 DB에 관광지가 101개 이상 있어야 해요");
        for (int i = 0; i < 100; i++) {
            board.addWish(roomId, "rb_a", places.get(i), null);
        }
        ApiException e = fail(() -> board.addWish(roomId, "rb_a", places.get(100), null));
        assertEquals(HttpStatus.CONFLICT, e.getStatus());
    }

    @Test
    void addWish_nonMember_forbidden() {
        ApiException e = fail(() -> board.addWish(roomId, "rb_out", places.get(0), null));
        assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
        assertEquals("들어갈 수 없는 방이에요.", e.getMessage());
    }

    @Test
    void removeWish_anyMemberCan_publishes() {
        RoomWish w = board.addWish(roomId, "rb_owner", places.get(0), null);
        board.removeWish(roomId, "rb_a", w.getWishId());
        assertTrue(mapper.listWishes(roomId, "rb_a").isEmpty());
        Map<?, ?> payload = (Map<?, ?>) events("WISH_REMOVED").get(0).payload();
        assertEquals(w.getWishId(), payload.get("wishId"));
    }

    @Test
    void wishFromOtherRoom_sameForbiddenMessage() {
        RoomWish other = board.addWish(otherRoomId, "rb_out", places.get(0), null);
        int id = other.getWishId();
        ApiException del = fail(() -> board.removeWish(roomId, "rb_a", id));
        ApiException like = fail(() -> board.like(roomId, "rb_a", id, true));
        ApiException missing = fail(() -> board.removeWish(roomId, "rb_a", 99_999_999));
        assertEquals(HttpStatus.FORBIDDEN, del.getStatus());
        assertEquals("들어갈 수 없는 방이에요.", del.getMessage());
        assertEquals(del.getMessage(), like.getMessage());
        assertEquals(del.getMessage(), missing.getMessage());
        assertEquals(1, mapper.listWishes(otherRoomId, "rb_out").size()); // 지워지지 않음
    }

    @Test
    void like_isIdempotent_andUnlike() {
        RoomWish w = board.addWish(roomId, "rb_owner", places.get(0), null);
        int id = w.getWishId();
        RoomWish first = board.like(roomId, "rb_a", id, true);
        RoomWish second = board.like(roomId, "rb_a", id, true);
        assertEquals(1, first.getLikeCount());
        assertEquals(1, second.getLikeCount());
        assertTrue(second.isLikedByMe());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM room_wish_likes WHERE wish_id = ?", Integer.class, id));

        RoomWish byOwner = board.like(roomId, "rb_owner", id, true);
        assertEquals(2, byOwner.getLikeCount());

        RoomWish off = board.like(roomId, "rb_a", id, false);
        RoomWish off2 = board.like(roomId, "rb_a", id, false);
        assertEquals(1, off.getLikeCount());
        assertFalse(off.isLikedByMe());
        assertEquals(1, off2.getLikeCount());

        RoomEvent last = events("WISH_LIKED").get(events("WISH_LIKED").size() - 1);
        Map<?, ?> p = (Map<?, ?>) last.payload();
        assertEquals(id, p.get("wishId"));
        assertEquals(1, p.get("likeCount"));
        assertEquals("rb_a", p.get("userId"));
        assertEquals(false, p.get("liked"));
    }

    @Test
    void like_nonMember_forbidden() {
        RoomWish w = board.addWish(roomId, "rb_owner", places.get(0), null);
        assertEquals(HttpStatus.FORBIDDEN, fail(() -> board.like(roomId, "rb_out", w.getWishId(), true)).getStatus());
    }

    // ---------- 할 일 ----------

    @Test
    void addTask_trimsAndAssigns() {
        RoomTask t = board.addTask(roomId, "rb_owner", "  숙소 예약  ", "rb_a");
        assertEquals("숙소 예약", t.getTitle());
        assertEquals("rb_a", t.getAssigneeId());
        assertEquals("에이", t.getAssigneeName());
        assertEquals("rb_owner", t.getCreatedBy());
        assertFalse(t.isDone());
        RoomTask noAssignee = board.addTask(roomId, "rb_owner", "렌터카", null);
        assertNull(noAssignee.getAssigneeId());
        assertEquals(2, events("TASK_ADDED").size());
    }

    @Test
    void addTask_titleLength_60ok_61bad_blankBad() {
        board.addTask(roomId, "rb_owner", "가".repeat(60), null);
        ApiException e = fail(() -> board.addTask(roomId, "rb_owner", "가".repeat(61), null));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        assertEquals("할 일은 1~60자로 써 주세요.", e.getMessage());
        assertEquals(HttpStatus.BAD_REQUEST, fail(() -> board.addTask(roomId, "rb_owner", "  ", null)).getStatus());
        assertEquals(HttpStatus.BAD_REQUEST, fail(() -> board.addTask(roomId, "rb_owner", null, null)).getStatus());
    }

    @Test
    void addTask_assigneeNotMember_badRequest() {
        ApiException e = fail(() -> board.addTask(roomId, "rb_owner", "표 끊기", "rb_out"));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        assertEquals("방 멤버만 담당자가 될 수 있어요.", e.getMessage());
        assertEquals(HttpStatus.BAD_REQUEST, fail(() -> board.addTask(roomId, "rb_owner", "표 끊기", "nobody")).getStatus());
    }

    @Test
    void addTask_limit100_conflict() {
        for (int i = 0; i < 100; i++) {
            board.addTask(roomId, "rb_a", "일" + i, null);
        }
        assertEquals(HttpStatus.CONFLICT, fail(() -> board.addTask(roomId, "rb_a", "하나 더", null)).getStatus());
    }

    @Test
    void addTask_nonMember_forbidden() {
        assertEquals(HttpStatus.FORBIDDEN, fail(() -> board.addTask(roomId, "rb_out", "x", null)).getStatus());
    }

    @Test
    void updateTask_partial_done_title_assignee_clear() {
        RoomTask t = board.addTask(roomId, "rb_owner", "숙소 예약", "rb_a");
        int id = t.getTaskId();

        RoomTask done = board.updateTask(roomId, "rb_a", id, new TaskRequest(null, null, null, true));
        assertTrue(done.isDone());
        assertEquals("숙소 예약", done.getTitle());
        assertEquals("rb_a", done.getAssigneeId()); // 안 바꾼 값은 그대로

        RoomTask renamed = board.updateTask(roomId, "rb_a", id, new TaskRequest(" 숙소 확정 ", "rb_owner", null, false));
        assertEquals("숙소 확정", renamed.getTitle());
        assertEquals("rb_owner", renamed.getAssigneeId());
        assertFalse(renamed.isDone());

        RoomTask cleared = board.updateTask(roomId, "rb_a", id, new TaskRequest(null, null, true, null));
        assertNull(cleared.getAssigneeId());
        assertNull(cleared.getAssigneeName());
        assertEquals(3, events("TASK_UPDATED").size());
    }

    @Test
    void updateTask_invalid_badRequest() {
        int id = board.addTask(roomId, "rb_owner", "표", null).getTaskId();
        assertEquals(HttpStatus.BAD_REQUEST,
                fail(() -> board.updateTask(roomId, "rb_a", id, new TaskRequest("  ", null, null, null))).getStatus());
        assertEquals(HttpStatus.BAD_REQUEST,
                fail(() -> board.updateTask(roomId, "rb_a", id, new TaskRequest(null, "rb_out", null, null))).getStatus());
    }

    @Test
    void taskFromOtherRoom_sameForbiddenMessage() {
        int other = board.addTask(otherRoomId, "rb_out", "남의 일", null).getTaskId();
        ApiException upd = fail(() -> board.updateTask(roomId, "rb_a", other, new TaskRequest(null, null, null, true)));
        ApiException del = fail(() -> board.removeTask(roomId, "rb_a", other));
        assertEquals(HttpStatus.FORBIDDEN, upd.getStatus());
        assertEquals("들어갈 수 없는 방이에요.", upd.getMessage());
        assertEquals(upd.getMessage(), del.getMessage());
        assertEquals(1, mapper.listTasks(otherRoomId).size());
    }

    @Test
    void removeTask_publishes() {
        int id = board.addTask(roomId, "rb_owner", "표", null).getTaskId();
        board.removeTask(roomId, "rb_a", id);
        assertTrue(mapper.listTasks(roomId).isEmpty());
        assertEquals(id, ((Map<?, ?>) events("TASK_REMOVED").get(0).payload()).get("taskId"));
    }

    @Test
    void assignee_clearedWhenMemberLeaves() {
        int id = board.addTask(roomId, "rb_owner", "표", "rb_a").getTaskId();
        rooms.removeMember(roomId, "rb_a", "rb_a");
        RoomTask t = mapper.listTasks(roomId).stream().filter(x -> x.getTaskId() == id).findFirst().orElseThrow();
        assertNull(t.getAssigneeId());
    }

    // ---------- 확정된 방 ----------

    @Test
    void confirmedRoom_wishWritesConflict_tasksStillWork() {
        RoomWish w = board.addWish(roomId, "rb_a", places.get(0), null);
        jdbc.update("UPDATE trip_rooms SET status = 'CONFIRMED' WHERE room_id = ?", roomId);
        assertEquals(HttpStatus.CONFLICT, fail(() -> board.addWish(roomId, "rb_a", places.get(1), null)).getStatus());
        assertEquals(HttpStatus.CONFLICT, fail(() -> board.removeWish(roomId, "rb_a", w.getWishId())).getStatus());
        assertEquals(HttpStatus.CONFLICT, fail(() -> board.like(roomId, "rb_a", w.getWishId(), true)).getStatus());
        board.addTask(roomId, "rb_a", "확정 뒤 할 일", null);
    }

    @Test
    void addTasksBatch_skipsDuplicatesAndPublishesAdded() {
        board.addTask(roomId, "rb_owner", "신분증 챙기기", null);
        TaskBatchResult res = board.addTasksBatch(roomId, "rb_a", List.of(" 신분증 챙기기 ", "보조배터리", "보조배터리", "  ", "핫팩"));
        assertEquals(2, res.added().size());
        assertEquals(3, res.skippedCount());
        assertEquals(3, mapper.listTasks(roomId).size());
        assertEquals(3, events("TASK_ADDED").size());
    }
}
