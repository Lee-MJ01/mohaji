package com.ssafy.bu0305.room;

import java.util.*;
import java.time.LocalDate;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.*;
import tools.jackson.databind.ObjectMapper;

/** 방 op가 사용하는 중첩 Day/블록 형태와 개인 계획의 저장 형태 사이의 변환. */
final class ProposalDocument {
    final Map<String,Object> plan = new LinkedHashMap<>();
    final List<List<Block>> days = new ArrayList<>();
    final List<String> dayStarts = new ArrayList<>();
    final Map<String,PlanTransit> transits = new HashMap<>();
    final ObjectMapper json;
    /** 경비 값 (시내 교통비·주차비, 38_plan_cost_extras.sql) — op 로는 바꾸지 않고 저장할 때 그대로 둔다 (RoomProposals.saveCost 가 바꾼다) */
    final Integer moveFare;
    final Integer moveFarePublic;
    final Integer parkingCost;

    static final class Block {
        public String uid;
        public int sidoCode;
        public Integer gugunCode;
        public String name;
        public String mode;
        public List<PlanItem> items = new ArrayList<>();
    }

    ProposalDocument(PlanDetail detail, int count, ObjectMapper json) {
        this.json = json;
        Plan p = detail.getPlan();
        moveFare = p.getMoveFare();
        moveFarePublic = p.getMoveFarePublic();
        parkingCost = p.getParkingCost();
        plan.put("title", p.getTitle());
        plan.put("budget", p.getBudget());
        plan.put("memo", p.getMemo());
        plan.put("defaultMode", p.getDefaultMode());
        plan.put("autoWalk", p.getAutoWalk());
        plan.put("dayStart", p.getDayStart());
        var starts = DayStarts.fromCsv(p.getDayStartsCsv());
        for (int i=0; i<count; i++) {
            days.add(new ArrayList<>());
            dayStarts.add(i < starts.size() ? starts.get(i) : null);
        }
        Map<Integer,Block> byId = new HashMap<>();
        for (PlanRegion region : detail.getRegions()) {
            Block b = new Block();
            b.uid = region.getUid();
            b.sidoCode = region.getSidoCode();
            b.gugunCode = region.getGugunCode();
            b.name = region.getName();
            b.mode = region.getMode();
            days.get(region.getDayNo()-1).add(b);
            byId.put(region.getRegionId(), b);
        }
        for (PlanItem item : detail.getItems()) byId.get(item.getRegionId()).items.add(item);
        for (PlanTransit t : detail.getTransits()) transits.put(byId.get(t.getToRegionId()).uid, t);
    }

    Map<String,Object> snapshot(long version, int proposal) {
        return Map.of("proposalId", proposal, "version", version, "plan", plan, "days", days,
                "dayCount", days.size(), "dayStarts", dayStarts, "transits", transits);
    }

    PlanRequest request(LocalDate start) {
        var req = json.convertValue(plan, PlanRequest.class);
        req.setStartDate(start);
        req.setEndDate(start.plusDays(days.size()-1));
        req.setDayStarts(dayStarts);
        req.setMoveFare(moveFare);
        req.setMoveFarePublic(moveFarePublic);
        req.setParkingCost(parkingCost);
        for (int d=0; d<days.size(); d++) {
            for (Block b : days.get(d)) {
                int idx = req.getRegions().size();
                var region = new PlanRegion();
                region.setDayNo(d+1);
                region.setSeq(idx+1);
                region.setUid(b.uid);
                region.setMode(b.mode);
                region.setSidoCode(b.sidoCode);
                region.setGugunCode(b.gugunCode);
                req.getRegions().add(region);
                for (PlanItem item : b.items) {
                    item.setRegionIdx(idx);
                    item.setDayNo(d+1);
                    req.getItems().add(item);
                }
                var t = transits.get(b.uid);
                if (t != null) {
                    t.setToRegionIdx(idx);
                    req.getTransits().add(t);
                }
            }
        }
        return req;
    }

    static String key(int sido, Integer gugun) {
        return sido <= 8 ? String.valueOf(sido) : sido + "-" + Objects.toString(gugun, "");
    }

    void normalize() {
        Set<String> alive = new HashSet<>();
        for (List<Block> day : days) {
            day.removeIf(b -> b.items.isEmpty());
            Block prev = null;
            for (Iterator<Block> it = day.iterator(); it.hasNext();) {
                Block b = it.next();
                if (prev != null && key(prev.sidoCode,prev.gugunCode).equals(key(b.sidoCode,b.gugunCode))) {
                    prev.items.addAll(b.items);
                    it.remove();
                } else {
                    alive.add(b.uid);
                    prev = b;
                }
            }
        }
        transits.keySet().retainAll(alive);
        if (alive.size() > 60) throw ApiException.badRequest("지역 블록은 60개까지 만들 수 있어요.");
    }
}
