package com.ssafy.bu0305.ai.itinerary;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.ssafy.bu0305.ai.dto.DraftAlternative;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.mapper.AttractionMapper;
import com.ssafy.bu0305.util.GeoUtil;

import lombok.RequiredArgsConstructor;

/**
 * AI 일정 초안의 좌표 보강 및 LLM 없이 근처 같은 종류 후보 2~3곳 조회·1클릭 교체 (F3).
 */
@Service
@RequiredArgsConstructor
public class DraftSwapService {

    static final int MAX_ALTERNATIVES = 3;
    private static final int FETCH_LIMIT = 30;
    private static final int RESTAURANT = 39;
    private static final Set<Integer> SIGHT_TYPES = Set.of(12, 14, 28, 38);

    private final AttractionMapper attractionMapper;

    /** 기존에 저장돼 좌표가 비어 있는 초안 항목에 관광지 좌표를 채워 돌려준다 (외부 API 없음) */
    public ItineraryDraft enrichCoordinates(ItineraryDraft draft) {
        if (draft == null || draft.days() == null || draft.days().isEmpty()) {
            return draft;
        }
        Set<Integer> missingNos = new HashSet<>();
        for (ItineraryDraft.Day d : draft.days()) {
            if (d == null || d.items() == null) {
                continue;
            }
            for (ItineraryDraft.Item it : d.items()) {
                if (it != null && it.attractionNo() > 0 && (it.lat() == null || it.lng() == null)) {
                    missingNos.add(it.attractionNo());
                }
            }
        }
        if (missingNos.isEmpty()) {
            return draft;
        }
        List<Attraction> rows = attractionMapper.selectByNos(new ArrayList<>(missingNos));
        if (rows == null || rows.isEmpty()) {
            return draft;
        }
        Map<Integer, Attraction> byNo = new HashMap<>();
        for (Attraction a : rows) {
            if (a != null && a.getLatitude() != null && a.getLongitude() != null) {
                byNo.put(a.getNo(), a);
            }
        }
        if (byNo.isEmpty()) {
            return draft;
        }
        List<ItineraryDraft.Day> enrichedDays = new ArrayList<>(draft.days().size());
        for (ItineraryDraft.Day d : draft.days()) {
            if (d == null || d.items() == null) {
                enrichedDays.add(d);
                continue;
            }
            List<ItineraryDraft.Item> items = new ArrayList<>(d.items().size());
            for (ItineraryDraft.Item it : d.items()) {
                if (it != null && (it.lat() == null || it.lng() == null) && byNo.containsKey(it.attractionNo())) {
                    Attraction a = byNo.get(it.attractionNo());
                    items.add(new ItineraryDraft.Item(it.seq(), it.attractionNo(), it.name(), it.contentType(),
                            it.time(), it.stayMin(), it.reason(), it.indoorAlt(), a.getLatitude(), a.getLongitude()));
                } else {
                    items.add(it);
                }
            }
            enrichedDays.add(new ItineraryDraft.Day(d.dayNo(), d.date(), d.weather(), items));
        }
        return new ItineraryDraft(draft.draftId(), draft.conversationId(), draft.title(), draft.region(),
                draft.startDate(), draft.endDate(), draft.people(), draft.assumptions(), draft.mode(),
                enrichedDays, draft.issues(), draft.warnings(), draft.createdAt(), draft.undated());
    }

    /** 지정한 일차·순서의 장소와 근처 같은 종류 후보 최대 3곳을 고른다 (LLM 호출 없음) */
    public List<DraftAlternative> alternatives(ItineraryDraft draft, int dayNo, int seq) {
        ItineraryDraft.Item target = findItem(draft, dayNo, seq);
        Attraction base = attractionMapper.selectByNo(target.attractionNo());
        if (base == null || base.getLatitude() == null || base.getLongitude() == null) {
            return List.of();
        }
        double lat = base.getLatitude();
        double lng = base.getLongitude();
        Integer sidoCode = base.getAreaCode() != null ? base.getAreaCode()
                : (draft.region() != null ? draft.region().sidoCode() : null);
        int typeId = base.getContentTypeId() != null ? base.getContentTypeId() : 12;

        Set<Integer> exclude = allDraftAttractionNos(draft);
        List<Integer> excludeList = new ArrayList<>(exclude);

        Map<Integer, Attraction> gathered = new LinkedHashMap<>();
        List<Integer> primaryTypes = List.of(typeId);
        // 1단계: 반경 ~6km 같은 유형
        collect(gathered, sidoCode, primaryTypes, lat, lng, 0.06, excludeList);
        // 2단계: 부족하면 반경 ~15km 같은 유형
        if (gathered.size() < MAX_ALTERNATIVES) {
            collect(gathered, sidoCode, primaryTypes, lat, lng, 0.16, excludeList);
        }
        // 3단계: 관광·문화·레저·쇼핑 계열이고 여전히 부족하면 관광지+문화시설로 넓힌다
        if (gathered.size() < MAX_ALTERNATIVES && SIGHT_TYPES.contains(typeId)) {
            collect(gathered, sidoCode, List.of(12, 14), lat, lng, 0.16, excludeList);
        }
        // 4단계: 그래도 부족하면 같은 시도 안에서 넓게 찾는다
        if (gathered.size() < MAX_ALTERNATIVES) {
            collect(gathered, sidoCode, primaryTypes, lat, lng, 0.6, excludeList);
        }

        if (gathered.isEmpty()) {
            return List.of();
        }

        boolean eveningMeal = typeId == RESTAURANT && isEveningSlot(target.time());
        boolean replacingMarket = ItineraryRoutePlanner.isMarket(base.getTitle());

        return gathered.values().stream()
                .filter(a -> a.getLatitude() != null && a.getLongitude() != null)
                .map(a -> new Scored(a, GeoUtil.km(lat, lng, a.getLatitude(), a.getLongitude()),
                        penalty(a, eveningMeal, replacingMarket)))
                .sorted(Comparator
                        .comparingInt(Scored::penalty)
                        .thenComparingInt(Scored::distanceBucket)
                        .thenComparing(s -> !hasImage(s.attraction()))
                        .thenComparingDouble(Scored::km)
                        .thenComparingInt(s -> s.attraction().getNo()))
                .limit(MAX_ALTERNATIVES)
                .map(s -> toAlternative(s.attraction(), s.km()))
                .toList();
    }

    /** 초안의 (dayNo, seq) 장소를 새 관광지로 바꾼 새 ItineraryDraft 를 돌려준다 */
    public ItineraryDraft swap(ItineraryDraft draft, int dayNo, int seq, int newAttractionNo) {
        ItineraryDraft.Item target = findItem(draft, dayNo, seq);
        if (target.attractionNo() == newAttractionNo) {
            return enrichCoordinates(draft);
        }
        Set<Integer> used = allDraftAttractionNos(draft);
        if (used.contains(newAttractionNo)) {
            throw ApiException.conflict("이미 일정에 들어 있는 장소예요.");
        }
        Attraction next = attractionMapper.selectByNo(newAttractionNo);
        if (next == null) {
            throw ApiException.notFound("바꿀 장소를 찾을 수 없어요.");
        }
        String label = next.getContentTypeName() != null && !next.getContentTypeName().isBlank()
                ? next.getContentTypeName()
                : ContentTypeLabel.of(next.getContentTypeId() == null ? 0 : next.getContentTypeId());

        List<ItineraryDraft.Day> updatedDays = new ArrayList<>(draft.days().size());
        for (ItineraryDraft.Day d : draft.days()) {
            List<ItineraryDraft.Item> updatedItems = new ArrayList<>(d.items().size());
            for (ItineraryDraft.Item it : d.items()) {
                if (d.dayNo() == dayNo && it.seq() == seq) {
                    updatedItems.add(new ItineraryDraft.Item(
                            it.seq(),
                            next.getNo(),
                            next.getTitle(),
                            label,
                            it.time(),
                            it.stayMin(),
                            "근처 비슷한 곳으로 바꿨어요",
                            null,
                            next.getLatitude(),
                            next.getLongitude()));
                } else if (it.indoorAlt() != null && it.indoorAlt().attractionNo() == newAttractionNo) {
                    // 새로 넣은 장소가 다른 항목의 비 대안과 겹치지 않도록 대안을 비운다
                    updatedItems.add(new ItineraryDraft.Item(
                            it.seq(), it.attractionNo(), it.name(), it.contentType(),
                            it.time(), it.stayMin(), it.reason(), null, it.lat(), it.lng()));
                } else {
                    updatedItems.add(it);
                }
            }
            updatedDays.add(new ItineraryDraft.Day(d.dayNo(), d.date(), d.weather(), updatedItems));
        }
        ItineraryDraft updated = new ItineraryDraft(draft.draftId(), draft.conversationId(), draft.title(),
                draft.region(), draft.startDate(), draft.endDate(), draft.people(), draft.assumptions(),
                draft.mode(), updatedDays, draft.issues(), draft.warnings(), draft.createdAt(), draft.undated());
        return enrichCoordinates(updated);
    }

    private void collect(Map<Integer, Attraction> out, Integer sidoCode, List<Integer> types,
            double lat, double lng, double delta, List<Integer> excludeNos) {
        List<Attraction> found = attractionMapper.selectNearbyByTypes(sidoCode, types, lat, lng, delta, excludeNos,
                FETCH_LIMIT);
        if (found == null) {
            return;
        }
        for (Attraction a : found) {
            if (a != null && a.getLatitude() != null && a.getLongitude() != null) {
                out.putIfAbsent(a.getNo(), a);
            }
        }
    }

    private static ItineraryDraft.Item findItem(ItineraryDraft draft, int dayNo, int seq) {
        if (draft == null || draft.days() == null) {
            throw ApiException.notFound("일정 초안을 찾을 수 없어요.");
        }
        for (ItineraryDraft.Day d : draft.days()) {
            if (d != null && d.dayNo() == dayNo && d.items() != null) {
                for (ItineraryDraft.Item it : d.items()) {
                    if (it != null && it.seq() == seq) {
                        return it;
                    }
                }
            }
        }
        throw ApiException.notFound("바꿀 장소를 찾을 수 없어요.");
    }

    private static Set<Integer> allDraftAttractionNos(ItineraryDraft draft) {
        Set<Integer> nos = new HashSet<>();
        if (draft != null && draft.days() != null) {
            for (ItineraryDraft.Day d : draft.days()) {
                if (d != null && d.items() != null) {
                    for (ItineraryDraft.Item it : d.items()) {
                        if (it != null && it.attractionNo() > 0) {
                            nos.add(it.attractionNo());
                        }
                    }
                }
            }
        }
        return nos;
    }

    private static boolean isEveningSlot(String time) {
        if (time == null || time.length() < 2) {
            return false;
        }
        try {
            int hour = Integer.parseInt(time.substring(0, 2));
            return hour >= 17;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static int penalty(Attraction a, boolean eveningMeal, boolean replacingMarket) {
        int p = 0;
        if (eveningMeal && ItineraryRoutePlanner.isDessertOrCafe(a.getTitle())) {
            p += 2;
        }
        if (replacingMarket && ItineraryRoutePlanner.isMarket(a.getTitle())) {
            p += 1;
        }
        return p;
    }

    private static boolean hasImage(Attraction a) {
        return a.getFirstImage1() != null && !a.getFirstImage1().isBlank();
    }

    private static DraftAlternative toAlternative(Attraction a, double km) {
        String label = a.getContentTypeName() != null && !a.getContentTypeName().isBlank()
                ? a.getContentTypeName()
                : ContentTypeLabel.of(a.getContentTypeId() == null ? 0 : a.getContentTypeId());
        double roundedKm = Math.round(km * 10.0) / 10.0;
        return new DraftAlternative(
                a.getNo(),
                a.getTitle(),
                label,
                a.getAddr1(),
                a.getFirstImage1(),
                a.getLatitude(),
                a.getLongitude(),
                roundedKm);
    }

    private record Scored(Attraction attraction, double km, int penalty) {
        int distanceBucket() {
            if (km <= 3.0) {
                return 0;
            }
            if (km <= 8.0) {
                return 1;
            }
            return 2;
        }
    }
}
