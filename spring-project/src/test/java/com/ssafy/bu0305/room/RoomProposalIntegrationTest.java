package com.ssafy.bu0305.room;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import com.ssafy.bu0305.ai.itinerary.ItineraryDraft;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.service.PlanService;

@SpringBootTest(properties="enjoytrip.news.auto-crawl=false")
class RoomProposalIntegrationTest {
    @Autowired RoomService rooms;
    @Autowired RoomPlanService roomPlan;
    @Autowired RoomProposals service;
    @Autowired JdbcTemplate db;
    @Autowired PlanService plans;
    @Autowired tools.jackson.databind.ObjectMapper json;
    Member owner,editor;
    String room;
    int proposal;

    Member member() {
        String id="rp"+UUID.randomUUID().toString().substring(0,12);
        db.update("INSERT INTO members(user_id,user_name,user_pw,email_id,email_domain) VALUES(?,?,'x',?,'test.com')",id,id,id);
        Member m=new Member();
        m.setUserId(id);
        m.setUserName(id);
        return m;
    }
    @BeforeEach void create() {
        owner=member();
        editor=member();
        var snap=rooms.create(owner.getUserId(),"공동 편집");
        room=snap.room().getRoomId();
        rooms.join(snap.inviteToken(),editor.getUserId());
        proposal=service.create(room,editor,"함께 만드는 안");
    }
    @AfterEach void clean() {
        if (room!=null) db.update("DELETE FROM trip_rooms WHERE room_id=?",room);
        for (Member m : Arrays.asList(editor,owner)) if (m!=null)
            db.update("DELETE FROM members WHERE user_id=?",m.getUserId());
    }
    RoomProposals.Edit op(Map<String,Object> op) {
        return new RoomProposals.Edit(UUID.randomUUID(),0L,op);
    }
    RoomProposals.Edit add(int sido,String after) {
        Map<String,Object> block=new HashMap<>();
        block.put("uid",UUID.randomUUID().toString());
        block.put("dayNo",1);
        block.put("afterBlockUid",after);
        var place=Map.of("name","산책", "lat",37.5,"lng",127.0,"sidoCode",sido,"kind","PLACE");
        var item=Map.of("uid",UUID.randomUUID().toString(),"place",place);
        return op(Map.of("type","ADD_ITEM","item",item,"to",Map.of("newBlock",block)));
    }

    @Test void replayVoteConfirmTakeAndReopen() {
        var edit=op(Map.of("type","ADD_DAY"));
        service.edit(room,editor,proposal,edit);
        assertEquals(1L,((Number)service.edit(room,editor,proposal,edit).get("version")).longValue());
        assertEquals(2,service.snapshot(room,owner,proposal).get("dayCount"));
        for (int i=2;i<10;i++) service.edit(room,owner,proposal,op(Map.of("type","ADD_DAY")));
        assertThrows(ApiException.class,()->service.edit(room,editor,proposal,op(Map.of("type","ADD_DAY"))));
        int other=service.create(room,owner,"다른 안");
        service.vote(room,editor,other);
        service.unvote(room,editor);
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM room_votes WHERE room_id=?",Integer.class,room));
        service.vote(room,editor,proposal);
        assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM room_votes WHERE room_id=?",Integer.class,room));
        assertThrows(ApiException.class,()->service.confirm(room,editor,proposal));
        // 장소가 하나도 없는 안은 확정할 수 없다
        assertThrows(ApiException.class,()->service.confirm(room,owner,proposal));
        assertEquals("PLANNING",service.board(room,editor).status());
        service.edit(room,editor,proposal,add(1,null));
        assertEquals(1L,((Number)service.board(room,editor).proposals().stream()
                .filter(p->((Number)p.get("proposalId")).intValue()==proposal).findFirst().orElseThrow()
                .get("placeCount")).longValue());
        service.confirm(room,owner,proposal);
        // 확정 시 방 대화에 시스템 메시지가 남는다
        Integer confirmMsg = db.queryForObject(
                "SELECT COUNT(*) FROM room_messages WHERE room_id=? AND kind='SYSTEM' AND content LIKE '%확정됐어요%'",
                Integer.class, room);
        assertTrue(confirmMsg != null && confirmMsg >= 1);
        assertThrows(ApiException.class,()->service.vote(room,editor,other));
        assertThrows(ApiException.class,()->service.edit(room,owner,proposal,op(Map.of("type","ADD_DAY"))));
        int copy=service.take(room,editor);
        assertEquals(copy,service.take(room,editor));
        assertEquals(editor.getUserId(),plans.get(copy,editor).getPlan().getUserId());
        // 가져가기 제목에 (복사)가 붙지 않는다
        assertEquals("함께 만드는 안", plans.get(copy,editor).getPlan().getTitle());
        assertThrows(ApiException.class,()->plans.get(service.planId(room,proposal),owner));
        service.reopen(room,owner);
        assertEquals("PLANNING",service.board(room,editor).status());
        // 방 1인 예산 설정 시 계획안 스냅샷 예산에 연동된다
        roomPlan.setBudget(room, owner.getUserId(), 250_000);
        Map<?, ?> snapPlan = (Map<?, ?>) service.snapshot(room, owner, proposal).get("plan");
        assertEquals(250_000, ((Number) snapPlan.get("budget")).intValue());
    }

    @Test void costValuesAreAddedToBoardAndSurviveOps() {
        int plan=service.planId(room,proposal);
        service.edit(room,editor,proposal,add(1,null));
        db.update("UPDATE plan_items SET cost=10000 WHERE plan_id=?",plan);
        service.saveCost(room,editor,proposal,new RoomProposals.Cost(4200,9999,3000));
        assertEquals(4200,db.queryForObject("SELECT move_fare_public FROM plans WHERE plan_id=?",Integer.class,plan)); // 전체보다 클 수 없다

        var row=service.board(room,owner).proposals().stream()
                .filter(p->((Number)p.get("proposalId")).intValue()==proposal).findFirst().orElseThrow();
        assertEquals(10000+4200+3000,((Number)row.get("estimatedCost")).intValue());
        assertEquals(3000,((Number)row.get("parkingCost")).intValue());
        @SuppressWarnings("unchecked")
        var saved=(Map<String,Object>)service.snapshot(room,owner,proposal).get("savedCost");
        assertEquals(4200,((Number)saved.get("moveFare")).intValue());

        // 다른 편집(op)이 계획을 다시 저장해도 경비 값은 남는다
        service.edit(room,owner,proposal,op(Map.of("type","ADD_DAY")));
        assertEquals(3000,db.queryForObject("SELECT parking_cost FROM plans WHERE plan_id=?",Integer.class,plan));
        assertThrows(ApiException.class,()->service.saveCost(room,editor,proposal,new RoomProposals.Cost(-1,null,null)));
        Member stranger=member();
        try {
            assertThrows(ApiException.class,()->service.saveCost(room,stranger,proposal,new RoomProposals.Cost(1,1,1)));
        } finally {
            db.update("DELETE FROM members WHERE user_id=?",stranger.getUserId());
        }
    }

    @Test void boardSerializesDatesAsCalendarDateStrings() {
        db.update("UPDATE plans SET start_date=?,end_date=? WHERE plan_id=?",
                LocalDate.of(2026, 12, 16), LocalDate.of(2026, 12, 17), service.planId(room, proposal));

        var listed = json.valueToTree(service.board(room, editor)).path("proposals").path(0);
        assertTrue(listed.path("startDate").isString());
        assertEquals("2026-12-16", listed.path("startDate").asString());
        assertTrue(listed.path("endDate").isString());
        assertEquals("2026-12-17", listed.path("endDate").asString());
    }

    @Test void copiedPlansArePrivateAndRemovalIsScopedToRoom() {
        int original=plans.create(editor,personalRequest("내 일정"));
        int copy=service.create(room,editor,"복사한 안",original,null);
        assertNotEquals(original,service.planId(room,copy));
        assertThrows(ApiException.class,()->service.create(room,owner,"무단 복사",original,null));
        assertEquals(1,plans.mine(editor).size());
        assertTrue(plans.mine(owner).isEmpty());
        rooms.transferOwner(room,owner.getUserId(),editor.getUserId());
        assertEquals("복사한 안",service.snapshot(room,editor,copy).get("plan") instanceof Map<?,?> p ? p.get("title") : null);
        service.remove(room,editor,copy);
        assertThrows(ApiException.class,()->service.snapshot(room,owner,copy));
        assertEquals("내 일정",plans.get(original,editor).getPlan().getTitle());
    }

    @Test void undatedAiDraftUsesRoomStartAndKeepsDuration() {
        LocalDate start = LocalDate.now(ZoneId.of("Asia/Seoul")).plusDays(4);
        roomPlan.setTripDates(room, owner.getUserId(), start, start.plusDays(2));
        int attraction = db.queryForObject("SELECT no FROM attractions LIMIT 1", Integer.class);
        ItineraryDraft draft = new ItineraryDraft("d", "c", "날짜 미정 여행", null, null, null, 2,
                List.of(), "AI", List.of(
                        new ItineraryDraft.Day(1, null, null, List.of(
                                new ItineraryDraft.Item(1, attraction, "장소", "관광지", "10:00", 60, null, null))),
                        new ItineraryDraft.Day(2, null, null, List.of()),
                        new ItineraryDraft.Day(3, null, null, List.of())),
                List.of(), List.of(), null, true);

        int aiProposal = service.create(room, editor, null, null, draft);
        int planId = service.planId(room, aiProposal);
        assertEquals(start, db.queryForObject("SELECT start_date FROM plans WHERE plan_id=?", LocalDate.class, planId));
        assertEquals(start.plusDays(2), db.queryForObject("SELECT end_date FROM plans WHERE plan_id=?", LocalDate.class, planId));
        assertEquals(3, service.snapshot(room, owner, aiProposal).get("dayCount"));
    }

    private com.ssafy.bu0305.model.dto.PlanRequest personalRequest(String title) {
        var request=new com.ssafy.bu0305.model.dto.PlanRequest();
        request.setTitle(title);
        request.setStartDate(java.time.LocalDate.now());
        request.setEndDate(request.getStartDate().plusDays(1));
        return request;
    }

    @Test void concurrentNormalizedCandidatesFrom59Blocks() throws Exception {
        int plan=service.planId(room,proposal);
        String last=null;
        for(int i=0;i<59;i++) {
            int sido=1+i%2;
            last=UUID.randomUUID().toString();
            db.update("INSERT INTO plan_regions(plan_id,uid,day_no,seq,sido_code) VALUES(?,?,1,?,?)",plan,last,i+1,sido);
            db.update("""
                INSERT INTO plan_items(plan_id,uid,region_id,day_no,seq,place_name,place_lat,place_lng,place_sido)
                SELECT ?,UUID(),region_id,1,?,'산책',37.5,127,? FROM plan_regions WHERE plan_id=? AND uid=?
                """,plan,i+1,sido,plan,last);
        }
        final String anchor=last;
        var start=new CountDownLatch(1);
        try(var pool=Executors.newFixedThreadPool(2)) {
            List<Future<Boolean>> result=new ArrayList<>();
            for(int sido:List.of(3,4)) result.add(pool.submit(()->{
                start.await();
                try {
                    service.edit(room,sido==3?owner:editor,proposal,add(sido,anchor));
                    return true;
                } catch(ApiException e) {
                    assertTrue(e.getMessage().contains("60"),e.getMessage());
                    return false;
                }
            }));
            start.countDown();
            assertNotEquals(result.get(0).get(30,TimeUnit.SECONDS),result.get(1).get(30,TimeUnit.SECONDS));
        }
        assertEquals(60,db.queryForObject("SELECT COUNT(*) FROM plan_regions WHERE plan_id=?",Integer.class,plan));
        assertEquals(1L,service.snapshot(room,editor,proposal).get("version"));
        service.edit(room,editor,proposal,add(1,null)); // 앞의 같은 지역과 합쳐 여전히 60개
        assertEquals(60,db.queryForObject("SELECT COUNT(*) FROM plan_regions WHERE plan_id=?",Integer.class,plan));
    }
}
