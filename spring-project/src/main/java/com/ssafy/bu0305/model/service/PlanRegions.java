package com.ssafy.bu0305.model.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.ssafy.bu0305.model.dto.PlanItem;
import com.ssafy.bu0305.model.dto.PlanRegion;
import com.ssafy.bu0305.model.dto.RegionKey;

/** 지역 블록 묶기 · 저장된 블록과 장소 잇기 */
final class PlanRegions {

    private PlanRegions() {
    }

    /**
     * 같은 Day 안에서 연속한 같은 지역 장소를 한 블록으로 묶는다 (기존 계획·예전 클라이언트 호환).
     * items 는 Day·순서대로 들어와야 하고, 각 장소의 regionIdx 를 채운다.
     */
    static List<PlanRegion> group(List<PlanItem> items) {
        List<PlanRegion> regions = new ArrayList<>();
        PlanRegion cur = null;
        for (PlanItem it : items) {
            RegionKey key = RegionKey.of(it.getAreaCode(), it.getSiGunGuCode());
            if (cur == null || cur.getDayNo() != it.getDayNo() || !cur.key().equals(key)) {
                cur = new PlanRegion();
                cur.setDayNo(it.getDayNo());
                cur.setSidoCode(key.sidoCode());
                cur.setGugunCode(key.gugunCode());
                cur.setName(RegionKey.name(it.getAreaCode(), it.getSidoName(), it.getGugunName()));
                regions.add(cur);
            }
            it.setRegionIdx(regions.size() - 1);
        }
        renumber(regions);
        return regions;
    }

    /**
     * 저장된 블록에 장소를 잇는다 (regionId → regionIdx). 블록이 없거나 블록 없는 장소가 하나라도 있으면
     * (10_plan_regions.sql 이전에 만든 계획) 전체를 다시 묶는다.
     */
    static List<PlanRegion> attach(List<PlanRegion> stored, List<PlanItem> items) {
        Map<Integer, Integer> idx = new HashMap<>();
        for (int i = 0; i < stored.size(); i++) {
            idx.put(stored.get(i).getRegionId(), i);
        }
        boolean complete = !stored.isEmpty() && items.stream().allMatch(it -> idx.containsKey(it.getRegionId()));
        if (!complete) {
            return group(items);
        }
        items.forEach(it -> it.setRegionIdx(idx.get(it.getRegionId())));
        return stored;
    }

    /** Day 별 블록 순서를 1부터 다시 매긴다 (목록 순서 유지) */
    static void renumber(List<PlanRegion> regions) {
        Map<Integer, Integer> seqByDay = new HashMap<>();
        regions.forEach(r -> r.setSeq(seqByDay.merge(r.getDayNo(), 1, Integer::sum)));
    }
}
