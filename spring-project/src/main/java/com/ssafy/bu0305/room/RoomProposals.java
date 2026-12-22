package com.ssafy.bu0305.room;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.ai.itinerary.DraftPlanConverter;
import com.ssafy.bu0305.ai.itinerary.ItineraryDraft;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.PlanRequest;
import com.ssafy.bu0305.model.service.PlanService;
import com.ssafy.bu0305.room.dto.TripRoom;
import com.ssafy.bu0305.room.event.RoomEvent.Actor;
import com.ssafy.bu0305.room.event.RoomEventPublisher;
import lombok.RequiredArgsConstructor;

@Service
@Transactional
@RequiredArgsConstructor
public class RoomProposals {
    private final JdbcTemplate db;
    private final RoomAccess access;
    private final PlanService plans;
    private final RoomEventPublisher events;

    private final RoomChatService chat;
    private final TripRoomMapper roomMapper;
    private final ProposalEditor editor;
    private final tools.jackson.databind.ObjectMapper json;

    public record Edit(java.util.UUID opId, Long baseVersion, Map<String,Object> op) {}

    private Member owner(TripRoom room) {
        Member owner = new Member();
        owner.setUserId(room.getOwnerId());
        return owner;
    }

    @Transactional(readOnly = true)
    public Map<String,Object> snapshot(String id, Member me, int proposal) {
        TripRoom room = access.requireMember(id, me.getUserId());
        int plan = planId(id, proposal);
        var row = db.queryForMap("SELECT day_count,version FROM room_proposals WHERE proposal_id=?", proposal);
        var detail = plans.getRoomPlan(plan,owner(room));
        // 계획안 자체 예산이 비어 있으면 방 1인 예산을 그대로 반영해 보여 준다
        if ((detail.getPlan().getBudget() == null || detail.getPlan().getBudget() <= 0)
                && room.getBudgetPerPerson() != null && room.getBudgetPerPerson() > 0) {
            detail.getPlan().setBudget(room.getBudgetPerPerson());
        }
        var doc = new ProposalDocument(detail, ((Number)row.get("day_count")).intValue(),json);
        var snapshot = new java.util.LinkedHashMap<>(doc.snapshot(((Number)row.get("version")).longValue(), proposal));
        snapshot.put("startDate",detail.getPlan().getStartDate());
        var saved = new java.util.HashMap<String,Object>(); // 저장된 경비 값 (null = 계산한 적 없음)
        saved.put("moveFare", doc.moveFare);
        saved.put("moveFarePublic", doc.moveFarePublic);
        saved.put("parkingCost", doc.parkingCost);
        snapshot.put("savedCost", saved);
        return snapshot;
    }

    public Map<String,Object> edit(String id, Member me, int proposal, Edit edit) {
        TripRoom room = access.requireMember(id, me.getUserId(), true);
        int plan = planId(id, proposal);
        if (edit.opId()==null || edit.baseVersion()==null || edit.baseVersion()<0 || edit.op()==null)
            throw ApiException.badRequest("편집 요청 형식을 확인해 주세요.");
        String opId=edit.opId().toString();
        var row=db.queryForMap("SELECT day_count,version FROM room_proposals WHERE proposal_id=? FOR UPDATE",proposal);
        var receipt=db.queryForList("SELECT actor_id,result FROM room_proposal_ops WHERE proposal_id=? AND op_id=?",proposal,opId);
        if (!receipt.isEmpty()) {
            if (!me.getUserId().equals(receipt.getFirst().get("actor_id"))) throw ApiException.conflict("이미 사용한 편집 번호예요.");
            return json.readValue(receipt.getFirst().get("result").toString(), new tools.jackson.core.type.TypeReference<Map<String,Object>>(){});
        }
        access.requirePlanning(room);
        long version=((Number)row.get("version")).longValue();
        if (edit.baseVersion()>version) throw ApiException.conflict("계획안을 다시 받아 주세요.");
        Member owner=owner(room);
        var detail=plans.getRoomPlan(plan,owner);
        var doc=new ProposalDocument(detail, ((Number)row.get("day_count")).intValue(),json);
        try {
            editor.apply(doc,edit.op());
            plans.updateRoomPlan(owner,plan,doc.request(detail.getPlan().getStartDate()));
        } catch (tools.jackson.core.JacksonException | IllegalArgumentException ex) {
            throw ApiException.badRequest("편집 값의 형식을 확인해 주세요.");
        }
        db.update("UPDATE room_proposals SET version=?,day_count=? WHERE proposal_id=?",version+1,doc.days.size(),proposal);
        Map<String,Object> ack=Map.of("proposalId",proposal,"opId",opId,"version",version+1,"op",edit.op());
        db.update("INSERT INTO room_proposal_ops(proposal_id,op_id,version,actor_id,result) VALUES(?,?,?,?,?)",
                proposal,opId,version+1,me.getUserId(),json.writeValueAsString(ack));
        roomMapper.touchActivity(id);
        if ("REMOVE_DAY".equals(edit.op().get("type"))) chat.system(id,me.getUserName()+"님이 계획안에서 하루를 지웠어요.");
        events.publish("PROPOSAL_OP",id,new Actor(me.getUserId(),me.getUserName()),ack);
        return ack;
    }

    /** 계획안 경비 값 (편집 화면이 계산한 시내 교통비·주차비, 1인 기준) */
    public record Cost(Integer moveFare, Integer moveFarePublic, Integer parkingCost) {}

    static final int MAX_COST = 100_000_000;

    /**
     * 계획안 경비 값 저장 : 길찾기·주차장 조회 결과라 편집 화면이 계산해 보낸다 (개인 계획은 저장 본문에 실려 온다).
     * 계획 내용을 바꾸지 않으므로 op·버전과 무관하고 확정된 방에서도 받는다. 값이 바뀌었을 때만 PROPOSAL_COST 를 알린다
     */
    public void saveCost(String id, Member me, int proposal, Cost cost) {
        access.requireMember(id, me.getUserId());
        int plan = planId(id, proposal);
        if (cost == null || badCost(cost.moveFare()) || badCost(cost.moveFarePublic()) || badCost(cost.parkingCost()))
            throw ApiException.badRequest("경비 값을 확인해 주세요.");
        Integer open = cost.moveFarePublic() != null && cost.moveFare() != null
                ? Integer.valueOf(Math.min(cost.moveFarePublic(), cost.moveFare())) : cost.moveFarePublic();
        int changed = db.update("""
            UPDATE plans SET move_fare=?, move_fare_public=?, parking_cost=?, updated_at=updated_at
            WHERE plan_id=? AND NOT (move_fare <=> ? AND move_fare_public <=> ? AND parking_cost <=> ?)
            """, cost.moveFare(), open, cost.parkingCost(), plan, cost.moveFare(), open, cost.parkingCost());
        if (changed > 0)
            events.publish("PROPOSAL_COST", id, new Actor(me.getUserId(), me.getUserName()), Map.of("proposalId", proposal));
    }

    private static boolean badCost(Integer v) {
        return v != null && (v < 0 || v > MAX_COST);
    }

    public record Board(String status, Integer confirmedProposalId, boolean owner, boolean canManage, List<Map<String,Object>> proposals) {}

    @Transactional(readOnly = true)
    public Board board(String id, Member me) {
        TripRoom room = access.requireMember(id, me.getUserId());
        var rows = db.queryForList("""
            SELECT rp.proposal_id AS proposalId, p.title, rp.day_count AS dayCount, rp.version,
                   u.user_name AS createdByName,
                   DATE_FORMAT(p.start_date,'%Y-%m-%d') AS startDate,
                   DATE_FORMAT(p.end_date,'%Y-%m-%d') AS endDate,
                   (SELECT COUNT(*) FROM plan_items i WHERE i.plan_id=p.plan_id) AS placeCount,
                   COALESCE((SELECT SUM(cost) FROM plan_items i WHERE i.plan_id=p.plan_id),0) +
                   COALESCE((SELECT SUM(fare) FROM plan_transits t WHERE t.plan_id=p.plan_id),0) +
                   COALESCE(p.move_fare,0) + COALESCE(p.parking_cost,0) AS estimatedCost,
                   p.parking_cost AS parkingCost,
                   (SELECT COUNT(*) FROM room_votes v WHERE v.proposal_id=rp.proposal_id) AS votes,
                   (SELECT COUNT(*) FROM room_votes v WHERE v.proposal_id=rp.proposal_id AND v.user_id=?) AS myVote
            FROM room_proposals rp JOIN plans p ON p.plan_id=rp.plan_id
            LEFT JOIN members u ON u.user_id=rp.created_by
            WHERE rp.room_id=? ORDER BY rp.proposal_id
            """, me.getUserId(), id);
        var mine = roomMapper.findMember(id, me.getUserId());
        boolean owner = me.getUserId().equals(room.getOwnerId());
        boolean canManage = owner || (mine != null && ("OWNER".equals(mine.getRole()) || "MANAGER".equals(mine.getRole())));
        return new Board(room.getStatus(), room.getConfirmedProposalId(), owner, canManage, rows);
    }

    public int create(String id, Member me, String title) {
        return create(id, me, title, null, null);
    }

    public int create(String id, Member me, String title, Integer original, ItineraryDraft aiDraft) {
        TripRoom room = access.requirePlanning(access.requireMember(id, me.getUserId(), true));
        LocalDate start = room.getTripStart();
        LocalDate end = room.getTripEnd();
        if (start == null) {
            start = room.getDateWindowStart();
            if (start == null) {
                start = aiDraft != null && aiDraft.undated() ? LocalDate.now(ZoneId.of("Asia/Seoul")) : LocalDate.now();
            }
            end = start;
        }
        var request = new PlanRequest();
        request.setTitle(title);
        request.setStartDate(start);
        request.setEndDate(end);
        if (room.getBudgetPerPerson() != null && room.getBudgetPerPerson() > 0) {
            request.setBudget(room.getBudgetPerPerson());
        }
        Member owner = new Member();
        owner.setUserId(room.getOwnerId());
        String source = "MANUAL";
        int plan;
        if (original != null) {
            var detail = plans.get(original, me);
            if (!detail.isMine()) throw ApiException.forbidden("내 계획만 가져올 수 있어요.");
            long days = ChronoUnit.DAYS.between(detail.getPlan().getStartDate(),detail.getPlan().getEndDate()) + 1;
            if (days > 10) throw ApiException.badRequest("여행방 계획안은 10일까지예요.");
            String copyTitle = (title == null || title.isBlank()) ? stripCopySuffix(detail.getPlan().getTitle()) : title;
            plan = plans.copyFor(owner,original,copyTitle);
            end = start.plusDays(days-1);
            if (room.getBudgetPerPerson() != null && room.getBudgetPerPerson() > 0) {
                db.update("UPDATE plans SET start_date=?,end_date=?,budget=? WHERE plan_id=?",start,end,room.getBudgetPerPerson(),plan);
            } else {
                db.update("UPDATE plans SET start_date=?,end_date=? WHERE plan_id=?",start,end,plan);
            }
            source = "COPY";
        } else if (aiDraft != null) {
            PlanRequest draft = DraftPlanConverter.toRequest(aiDraft, aiDraft.undated() ? start : null);
            long days = ChronoUnit.DAYS.between(draft.getStartDate(),draft.getEndDate()) + 1;
            if (days < 1 || days > 10) throw ApiException.badRequest("여행방 계획안은 1~10일이에요.");
            end = start.plusDays(days-1);
            draft.setStartDate(start);
            draft.setEndDate(end);
            if (room.getBudgetPerPerson() != null && room.getBudgetPerPerson() > 0) {
                draft.setBudget(room.getBudgetPerPerson());
            }
            plan = plans.create(owner,draft);
            source = "AI";
        } else {
            plan = plans.create(owner, request);
        }
        db.update("INSERT INTO room_proposals(room_id,plan_id,created_by,source,day_count) VALUES(?,?,?,?,?)",
                id, plan, me.getUserId(), source, ChronoUnit.DAYS.between(start, end) + 1);
        changed(id, me);
        return db.queryForObject("SELECT proposal_id FROM room_proposals WHERE plan_id=?", Integer.class, plan);
    }

    int planId(String id, int proposal) {
        var result = db.queryForList("SELECT plan_id FROM room_proposals WHERE room_id=? AND proposal_id=?", Integer.class, id, proposal);
        if (result.isEmpty()) throw ApiException.notFound("이 방에서 계획안을 찾을 수 없어요.");
        return result.getFirst();
    }

    public void remove(String id, Member me, int proposal) {
        access.requirePlanning(access.requireMember(id,me.getUserId(),true));
        int plan = planId(id,proposal);
        db.update("DELETE FROM plans WHERE plan_id=?",plan);
        changed(id,me);
    }

    public void vote(String id, Member me, int proposal) {
        access.requirePlanning(access.requireMember(id, me.getUserId(), true));
        planId(id, proposal);
        db.update("INSERT INTO room_votes(room_id,user_id,proposal_id) VALUES(?,?,?) ON DUPLICATE KEY UPDATE proposal_id=?",
                id, me.getUserId(), proposal, proposal);
        changed(id, me);
    }

    public void unvote(String id, Member me) {
        access.requirePlanning(access.requireMember(id, me.getUserId(), true));
        db.update("DELETE FROM room_votes WHERE room_id=? AND user_id=?", id, me.getUserId());
        changed(id, me);
    }

    public void confirm(String id, Member me, int proposal) {
        access.requirePlanning(access.requireManager(id, me.getUserId(), true));
        int pid = planId(id, proposal);
        Integer places = db.queryForObject("SELECT COUNT(*) FROM plan_items WHERE plan_id=?", Integer.class, pid);
        if (places == null || places == 0)
            throw ApiException.conflict("장소가 하나도 없는 계획안은 확정할 수 없어요. 함께 편집에서 장소를 먼저 담아 주세요.");
        String proposalTitle = db.queryForList("SELECT title FROM plans WHERE plan_id=?", String.class, pid)
                .stream().findFirst().orElse("계획안");
        db.update("UPDATE trip_rooms SET status='CONFIRMED',confirmed_proposal_id=? WHERE room_id=?", proposal, id);
        changed(id, me);
        chat.system(id, "🎉 '" + proposalTitle + "' 계획안으로 확정됐어요! 이제 각자 내 계획으로 가져갈 수 있어요.");
    }

    public void reopen(String id, Member me) {
        access.requireManager(id, me.getUserId(), true);
        db.update("UPDATE trip_rooms SET status='PLANNING',confirmed_proposal_id=NULL WHERE room_id=?", id);
        changed(id, me);
        chat.system(id, "계획안 확정을 풀었어요. 다시 함께 편집하고 투표할 수 있어요.");
    }

    public int take(String id, Member me) {
        TripRoom room = access.requireMember(id, me.getUserId(), true);
        if (!"CONFIRMED".equals(room.getStatus()) || room.getConfirmedProposalId() == null)
            throw ApiException.conflict("확정된 계획안이 있어야 가져갈 수 있어요.");
        var existing = db.queryForList("SELECT plan_id FROM room_takeaways WHERE room_id=? AND user_id=?",
                Integer.class, id, me.getUserId());
        if (!existing.isEmpty()) return existing.getFirst();
        int srcPlanId = planId(id, room.getConfirmedProposalId());
        String srcTitle = db.queryForList("SELECT title FROM plans WHERE plan_id=?", String.class, srcPlanId)
                .stream().findFirst().map(RoomProposals::stripCopySuffix).orElse(null);
        int copy = plans.copyFor(me, srcPlanId, srcTitle);
        db.update("INSERT INTO room_takeaways(room_id,user_id,plan_id) VALUES(?,?,?)", id, me.getUserId(), copy);
        return copy;
    }

    static String stripCopySuffix(String title) {
        if (title == null) return null;
        String clean = title.trim();
        while (clean.endsWith(" (복사)")) {
            clean = clean.substring(0, clean.length() - " (복사)".length()).trim();
        }
        return clean.isEmpty() ? title.trim() : clean;
    }

    private void changed(String id, Member me) {
        roomMapper.touchActivity(id);
        events.publish("PROPOSALS_CHANGED", id, new Actor(me.getUserId(), me.getUserName()), Map.of());
    }
}
