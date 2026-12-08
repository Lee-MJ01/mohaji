package com.ssafy.bu0305.room;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.LocalDate;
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
import com.ssafy.bu0305.room.dto.RoomAvailability;
import com.ssafy.bu0305.room.dto.RoomMessage;
import com.ssafy.bu0305.room.dto.TripRoom;
import com.ssafy.bu0305.room.event.RoomEvent;

/** 날짜 맞추기·예산 서비스 (로컬 MySQL 필요, 테스트 후 롤백) */
@SpringBootTest(properties = "enjoytrip.news.auto-crawl=false")
@Transactional
@RecordApplicationEvents
class RoomPlanServiceImplTest {

    @Autowired
    RoomPlanService plan;
    @Autowired
    RoomService rooms;
    @Autowired
    TripRoomMapper mapper;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    ApplicationEvents events;
    @Autowired
    Clock clock;

    String roomId;
    LocalDate today;

    @BeforeEach
    void setUp() {
        addMember("rp_owner", "방장");
        addMember("rp_a", "지영");
        addMember("rp_out", "남");
        roomId = rooms.create("rp_owner", "제주 여행").room().getRoomId();
        rooms.join(mapper.findRoom(roomId).getInviteToken(), "rp_a");
        today = LocalDate.now(clock);
    }

    private void addMember(String id, String name) {
        jdbc.update("INSERT INTO members (user_id, user_name, user_pw, email_id, email_domain) VALUES (?, ?, 'x', ?, 'test.com')",
                id, name, id);
    }

    private ApiException fail(Runnable r) {
        return assertThrows(ApiException.class, r::run);
    }

    private TripRoom room() {
        return mapper.findRoom(roomId);
    }

    private String lastMessageText() {
        return mapper.listMessages(roomId, null, 1).stream().map(RoomMessage::getContent).findFirst().orElse(null);
    }

    private List<String> types() {
        return events.stream(RoomEvent.class).map(RoomEvent::type).collect(Collectors.toList());
    }

    // ---------- 날짜 후보 기간 ----------

    @Test
    void dateWindow_92days_ok_93days_badRequest() {
        plan.setDateWindow(roomId, "rp_owner", today, today.plusDays(91)); // 92일
        assertEquals(today.plusDays(91), room().getDateWindowEnd());
        ApiException e = fail(() -> plan.setDateWindow(roomId, "rp_owner", today, today.plusDays(92))); // 93일
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        // 거절된 뒤에도 이전 값 그대로
        assertEquals(today.plusDays(91), room().getDateWindowEnd());
    }

    @Test
    void dateWindow_startYesterday_badRequest_today_ok() {
        assertEquals(HttpStatus.BAD_REQUEST,
                fail(() -> plan.setDateWindow(roomId, "rp_owner", today.minusDays(1), today.plusDays(3))).getStatus());
        plan.setDateWindow(roomId, "rp_owner", today, today); // 하루짜리 기간
        assertEquals(today, room().getDateWindowStart());
    }

    @Test
    void dateWindow_endBeforeStartOrNull_badRequest() {
        assertEquals(HttpStatus.BAD_REQUEST,
                fail(() -> plan.setDateWindow(roomId, "rp_owner", today.plusDays(5), today.plusDays(4))).getStatus());
        assertEquals(HttpStatus.BAD_REQUEST, fail(() -> plan.setDateWindow(roomId, "rp_owner", null, today)).getStatus());
        assertEquals(HttpStatus.BAD_REQUEST, fail(() -> plan.setDateWindow(roomId, "rp_owner", today, null)).getStatus());
    }

    @Test
    void dateWindow_editor_forbidden_nonMember_forbidden() {
        ApiException editor = fail(() -> plan.setDateWindow(roomId, "rp_a", today, today.plusDays(3)));
        assertEquals(HttpStatus.FORBIDDEN, editor.getStatus());
        assertEquals("방장이나 공동 방장만 할 수 있어요.", editor.getMessage());
        ApiException out = fail(() -> plan.setDateWindow(roomId, "rp_out", today, today.plusDays(3)));
        assertEquals("들어갈 수 없는 방이에요.", out.getMessage());
    }

    @Test
    void dateWindow_shrink_removesOutsideAvailability_andClearsTripDates() {
        plan.setDateWindow(roomId, "rp_owner", today, today.plusDays(20));
        plan.setMyDates(roomId, "rp_a", List.of(today.plusDays(1), today.plusDays(10), today.plusDays(15)));
        plan.setMyDates(roomId, "rp_owner", List.of(today.plusDays(12)));
        plan.setTripDates(roomId, "rp_owner", today.plusDays(10), today.plusDays(12));
        assertEquals(today.plusDays(10), room().getTripStart());

        Map<String, Object> payload = plan.setDateWindow(roomId, "rp_owner", today, today.plusDays(11));

        List<LocalDate> aDays = mapper.listAvailability(roomId).stream().filter(a -> "rp_a".equals(a.getUserId()))
                .map(RoomAvailability::getDay).collect(Collectors.toList());
        assertEquals(List.of(today.plusDays(1), today.plusDays(10)), aDays);
        assertTrue(mapper.listAvailability(roomId).stream().noneMatch(a -> "rp_owner".equals(a.getUserId())));
        // 여행 날짜(10~12)는 기간(0~11) 밖으로 나가서 해제
        assertNull(room().getTripStart());
        assertNull(room().getTripEnd());

        assertEquals(today, payload.get("start"));
        assertEquals(today.plusDays(11), payload.get("end"));
        assertNull(payload.get("tripStart"));
        assertNull(payload.get("tripEnd"));
        assertTrue(payload.containsKey("availability"));
        assertTrue(types().contains("DATE_WINDOW_SET"));
    }

    @Test
    void dateWindow_shrink_keepsTripDatesInside() {
        plan.setDateWindow(roomId, "rp_owner", today, today.plusDays(20));
        plan.setTripDates(roomId, "rp_owner", today.plusDays(2), today.plusDays(4));
        plan.setDateWindow(roomId, "rp_owner", today, today.plusDays(10));
        assertEquals(today.plusDays(2), room().getTripStart());
        assertEquals(today.plusDays(4), room().getTripEnd());
    }

    // ---------- 내 가능한 날 ----------

    @Test
    void myDates_noWindow_badRequest() {
        ApiException e = fail(() -> plan.setMyDates(roomId, "rp_a", List.of(today)));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        assertEquals("먼저 방장이 날짜 범위를 정해야 해요.", e.getMessage());
    }

    @Test
    void myDates_outsideWindow_badRequest_replaceAll_dedupes() {
        plan.setDateWindow(roomId, "rp_owner", today, today.plusDays(9));
        assertEquals(HttpStatus.BAD_REQUEST,
                fail(() -> plan.setMyDates(roomId, "rp_a", List.of(today, today.plusDays(10)))).getStatus());
        assertEquals(HttpStatus.BAD_REQUEST,
                fail(() -> plan.setMyDates(roomId, "rp_a", List.of(today.minusDays(1)))).getStatus());

        plan.setMyDates(roomId, "rp_a", List.of(today.plusDays(3), today.plusDays(1), today.plusDays(3)));
        Map<String, Object> p = plan.setMyDates(roomId, "rp_a", List.of(today.plusDays(5), today.plusDays(2)));
        List<LocalDate> days = mapper.listAvailability(roomId).stream().map(RoomAvailability::getDay)
                .collect(Collectors.toList());
        assertEquals(List.of(today.plusDays(2), today.plusDays(5)), days); // 전체 교체
        assertEquals("rp_a", p.get("userId"));
        assertEquals(List.of(today.plusDays(2), today.plusDays(5)), p.get("days"));

        plan.setMyDates(roomId, "rp_a", List.of()); // 전부 비우기
        assertTrue(mapper.listAvailability(roomId).isEmpty());
        assertTrue(types().contains("MY_DATES_UPDATED"));
    }

    @Test
    void myDates_nonMember_forbidden() {
        plan.setDateWindow(roomId, "rp_owner", today, today.plusDays(9));
        assertEquals(HttpStatus.FORBIDDEN, fail(() -> plan.setMyDates(roomId, "rp_out", List.of(today))).getStatus());
    }

    // ---------- 여행 날짜 ----------

    @Test
    void tripDates_10days_ok_11days_badRequest() {
        plan.setDateWindow(roomId, "rp_owner", today, today.plusDays(30));
        plan.setTripDates(roomId, "rp_owner", today.plusDays(1), today.plusDays(10)); // 10일
        ApiException e = fail(() -> plan.setTripDates(roomId, "rp_owner", today.plusDays(1), today.plusDays(11))); // 11일
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
    }

    @Test
    void tripDates_mustBeInsideWindow() {
        plan.setDateWindow(roomId, "rp_owner", today.plusDays(5), today.plusDays(15));
        assertEquals(HttpStatus.BAD_REQUEST,
                fail(() -> plan.setTripDates(roomId, "rp_owner", today.plusDays(4), today.plusDays(6))).getStatus());
        assertEquals(HttpStatus.BAD_REQUEST,
                fail(() -> plan.setTripDates(roomId, "rp_owner", today.plusDays(14), today.plusDays(16))).getStatus());
        plan.setTripDates(roomId, "rp_owner", today.plusDays(14), today.plusDays(15));
    }

    @Test
    void tripDates_noWindow_startYesterdayBad_todayOk() {
        assertEquals(HttpStatus.BAD_REQUEST,
                fail(() -> plan.setTripDates(roomId, "rp_owner", today.minusDays(1), today.plusDays(1))).getStatus());
        plan.setTripDates(roomId, "rp_owner", today, today.plusDays(2));
        assertEquals(today, room().getTripStart());
    }

    @Test
    void tripDates_endBeforeStart_orHalfNull_badRequest() {
        assertEquals(HttpStatus.BAD_REQUEST,
                fail(() -> plan.setTripDates(roomId, "rp_owner", today.plusDays(3), today.plusDays(2))).getStatus());
        assertEquals(HttpStatus.BAD_REQUEST, fail(() -> plan.setTripDates(roomId, "rp_owner", today, null)).getStatus());
    }

    @Test
    void tripDates_setAndClear_systemMessages() {
        LocalDate s = LocalDate.of(today.getYear() + 1, 12, 20);
        // 후보 기간이 없으면 시작 ≥ 오늘만 검사하므로 내년 12/20~12/22 가능
        plan.setTripDates(roomId, "rp_owner", s, s.plusDays(2));
        assertEquals("여행 날짜를 12/20~12/22로 정했어요", lastMessageText());
        assertEquals(s, room().getTripStart());
        assertTrue(types().contains("TRIP_DATES_SET"));

        Map<String, Object> cleared = plan.setTripDates(roomId, "rp_owner", null, null);
        assertEquals("여행 날짜를 다시 정하기로 했어요", lastMessageText());
        assertNull(room().getTripStart());
        assertNull(room().getTripEnd());
        assertNull(cleared.get("tripStart"));
    }

    @Test
    void tripDates_editor_forbidden() {
        ApiException e = fail(() -> plan.setTripDates(roomId, "rp_a", today, today.plusDays(1)));
        assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
        assertEquals("방장이나 공동 방장만 할 수 있어요.", e.getMessage());
    }

    // ---------- 예산 ----------

    @Test
    void budget_boundaries() {
        plan.setBudget(roomId, "rp_owner", 0);
        assertEquals(0, room().getBudgetPerPerson());
        plan.setBudget(roomId, "rp_owner", 10_000_000);
        assertEquals(10_000_000, room().getBudgetPerPerson());
        assertEquals(HttpStatus.BAD_REQUEST, fail(() -> plan.setBudget(roomId, "rp_owner", -1)).getStatus());
        assertEquals(HttpStatus.BAD_REQUEST, fail(() -> plan.setBudget(roomId, "rp_owner", 10_000_001)).getStatus());
        assertEquals(10_000_000, room().getBudgetPerPerson());
    }

    @Test
    void budget_ownerCanSet_editorForbidden_systemMessagesWithName() {
        ApiException editor = fail(() -> plan.setBudget(roomId, "rp_a", 300_000));
        assertEquals(HttpStatus.FORBIDDEN, editor.getStatus());
        assertEquals("방장이나 공동 방장만 할 수 있어요.", editor.getMessage());

        plan.setBudget(roomId, "rp_owner", 300_000);
        assertEquals("1인 예산을 30만 원으로 바꿨어요 — 방장", lastMessageText());
        plan.setBudget(roomId, "rp_owner", 12_500);
        assertEquals("1인 예산을 12,500원으로 바꿨어요 — 방장", lastMessageText());
        plan.setBudget(roomId, "rp_owner", 0);
        assertEquals("1인 예산을 0원으로 바꿨어요 — 방장", lastMessageText());
        plan.setBudget(roomId, "rp_owner", 10_000_000);
        assertEquals("1인 예산을 1,000만 원으로 바꿨어요 — 방장", lastMessageText());
        Map<String, Object> p = plan.setBudget(roomId, "rp_owner", null);
        assertEquals("1인 예산을 지웠어요 — 방장", lastMessageText());
        assertNull(room().getBudgetPerPerson());
        assertTrue(p.containsKey("budgetPerPerson"));
        assertTrue(types().contains("BUDGET_SET"));
    }

    @Test
    void budget_nonMember_forbidden() {
        assertEquals(HttpStatus.FORBIDDEN, fail(() -> plan.setBudget(roomId, "rp_out", 1000)).getStatus());
    }

    @Test
    void planning_confirmedRoom_conflict() {
        jdbc.update("UPDATE trip_rooms SET status = 'CONFIRMED' WHERE room_id = ?", roomId);
        assertEquals(HttpStatus.CONFLICT, fail(() -> plan.setBudget(roomId, "rp_owner", 1000)).getStatus());
        assertEquals(HttpStatus.CONFLICT,
                fail(() -> plan.setDateWindow(roomId, "rp_owner", today, today.plusDays(3))).getStatus());
    }
}
