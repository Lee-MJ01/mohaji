package com.ssafy.bu0305.ai.itinerary;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.ssafy.bu0305.ai.itinerary.CandidatePool.Candidate;
import com.ssafy.bu0305.util.GeoUtil;

/**
 * 비 오면 갈 실내 대안을 서버에서 다시 고른다 (직선거리, 외부 API 없음).
 * AI 대안이 15km 이내이고 이 초안에서 2번 이하 쓰였으면 유지, 아니면 가까운 실내 후보 중 2번 미만 쓰인 곳으로 바꾼다.
 * 15km 안에 없으면 대안 없음. 숙소는 대안 없음, AI 대안이 실내 유형이 아니면 교체. 날씨가 있는 날·음식점·실내 장소는 건드리지 않는다.
 */
public final class IndoorAltPicker {

    static final double MAX_KM = 15.0;
    static final int MAX_USE = 2;
    private static final int RESTAURANT = 39;
    private static final int LODGING = 32;
    private static final Set<Integer> INDOOR = Set.of(14, 38); // 문화시설, 쇼핑

    private IndoorAltPicker() {
    }

    public static List<ItineraryDraft.Day> repick(List<ItineraryDraft.Day> days, CandidatePool pool) {
        if (days == null || pool == null || pool.attractions() == null) {
            return days;
        }
        Map<Integer, Candidate> byNo = new HashMap<>();
        for (Candidate c : pool.attractions()) {
            byNo.put(c.attractionNo(), c);
        }
        Map<Integer, Integer> uses = new HashMap<>();
        for (ItineraryDraft.Day d : days) {
            for (ItineraryDraft.Item it : d.items()) {
                if (it.indoorAlt() != null) {
                    uses.merge(it.indoorAlt().attractionNo(), 1, Integer::sum);
                }
            }
        }
        List<ItineraryDraft.Day> out = new ArrayList<>();
        // 비 대안은 이 초안의 어느 날에도 이미 들어 있는 장소로 하지 않는다 (일정끼리 서로의 대안이 되는 교차 방지)
        Set<Integer> inPlan = new HashSet<>();
        for (ItineraryDraft.Day d : days) {
            for (ItineraryDraft.Item it : d.items()) {
                inPlan.add(it.attractionNo());
            }
        }
        for (ItineraryDraft.Day d : days) {
            boolean hasWeather = d.weather() != null
                    || (pool.weather() != null && d.date() != null && pool.weather().containsKey(d.date()));
            if (hasWeather) {
                out.add(d);
                continue;
            }
            Set<Integer> inDay = inPlan;
            List<ItineraryDraft.Item> items = new ArrayList<>();
            for (ItineraryDraft.Item it : d.items()) {
                Candidate c = byNo.get(it.attractionNo());
                if (c != null && c.contentTypeId() == LODGING) {
                    if (it.indoorAlt() != null) {
                        uses.merge(it.indoorAlt().attractionNo(), -1, Integer::sum);
                    }
                    items.add(new ItineraryDraft.Item(it.seq(), it.attractionNo(), it.name(), it.contentType(),
                            it.time(), it.stayMin(), it.reason(), null));
                    continue;
                }
                if (c == null || c.contentTypeId() == RESTAURANT || INDOOR.contains(c.contentTypeId())) {
                    if (it.indoorAlt() != null
                            && (inPlan.contains(it.indoorAlt().attractionNo())
                                    || uses.getOrDefault(it.indoorAlt().attractionNo(), 0) > MAX_USE)) {
                        // 시장 → 다른 시장처럼 일정 안 다른 장소를 대안으로 말했거나 같은 대안이 MAX_USE 를 넘기면 비운다
                        uses.merge(it.indoorAlt().attractionNo(), -1, Integer::sum);
                        items.add(new ItineraryDraft.Item(it.seq(), it.attractionNo(), it.name(), it.contentType(),
                                it.time(), it.stayMin(), it.reason(), null));
                        continue;
                    }
                    items.add(it);
                    continue;
                }
                ItineraryDraft.Alt alt = it.indoorAlt();
                Candidate cur = alt == null ? null : byNo.get(alt.attractionNo());
                if (cur != null && INDOOR.contains(cur.contentTypeId()) && !inDay.contains(cur.attractionNo())
                        && GeoUtil.km(c.lat(), c.lng(), cur.lat(), cur.lng()) <= MAX_KM
                        && uses.getOrDefault(cur.attractionNo(), 0) <= MAX_USE) {
                    items.add(it);
                    continue;
                }
                if (alt != null) {
                    uses.merge(alt.attractionNo(), -1, Integer::sum);
                }
                Candidate best = null;
                double bestKm = MAX_KM;
                for (Candidate x : pool.attractions()) {
                    if (!INDOOR.contains(x.contentTypeId()) || inDay.contains(x.attractionNo())
                            || uses.getOrDefault(x.attractionNo(), 0) >= MAX_USE) {
                        continue;
                    }
                    double km = GeoUtil.km(c.lat(), c.lng(), x.lat(), x.lng());
                    if (km <= bestKm) {
                        best = x;
                        bestKm = km;
                    }
                }
                ItineraryDraft.Alt next = null;
                if (best != null) {
                    uses.merge(best.attractionNo(), 1, Integer::sum);
                    next = new ItineraryDraft.Alt(best.attractionNo(), best.name());
                }
                items.add(new ItineraryDraft.Item(it.seq(), it.attractionNo(), it.name(), it.contentType(), it.time(),
                        it.stayMin(), it.reason(), next));
            }
            out.add(new ItineraryDraft.Day(d.dayNo(), d.date(), d.weather(), items));
        }
        return out;
    }
}
