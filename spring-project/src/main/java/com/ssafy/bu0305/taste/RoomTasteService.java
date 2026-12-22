package com.ssafy.bu0305.taste;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.room.RoomAccess;
import com.ssafy.bu0305.room.TripRoomMapper;
import com.ssafy.bu0305.room.dto.RoomMember;

import lombok.RequiredArgsConstructor;

/**
 * 여행방 취향 합의 : 멤버들의 밸런스 게임 결과를 합쳐 같은 편·갈리는 축·조언을 보여 주고,
 * 합친 취향으로 방 지역의 관광지를 골라 추천한다 (찜에 바로 담을 수 있게). 방 멤버만 볼 수 있다.
 */
@Service
@RequiredArgsConstructor
public class RoomTasteService {

    /** 한 지역에서 유형(관광지·문화시설·레포츠·쇼핑·음식점)마다 뽑는 후보 수. 번호 순으로 자르면 뒤쪽 유형이 통째로 빠진다 */
    static final int CANDIDATES_PER_TYPE = 600;
    static final int RECOMMEND = 12;
    /** 한 유형이 추천을 다 차지하지 않게 */
    static final int PER_TYPE = 4;
    /** 전국 추천 : 시도마다 유형별로 후보를 이만큼만 뽑고, 결과에는 시도당 최대 PER_SIDO 곳 */
    static final int NATIONWIDE_PER_TYPE_CANDIDATES = 60;
    static final int PER_SIDO = 2;

    /** 음식점 몇 곳 : 먹방 쪽이면 4, 반반이면 2, 구경 쪽이면 1 */
    static int restaurantQuota(int foodMean) {
        return foodMean >= GroupTaste.LEAN ? 4 : foodMean <= -GroupTaste.LEAN ? 1 : 2;
    }

    private final RoomAccess access;
    private final TripRoomMapper rooms;
    private final TasteService tastes;
    private final TasteMapper mapper;
    private final TasteAiExplainer explainer;

    public record Member(String userId, String userName, boolean done, String typeName, List<String> tags,
            Map<String, Integer> scores) {
    }

    public record Summary(List<Member> members, GroupTaste.Result group, Map<String, Integer> groupScores,
            Integer defaultSido) {
    }

    public record Pick(int no, String title, String addr1, String firstImage1, Integer contentTypeId,
            Double latitude, Double longitude, double score, List<String> reasons, Integer sidoCode,
            String sidoName, String aiReason) {
        Pick withAiReason(String reason) {
            return new Pick(no, title, addr1, firstImage1, contentTypeId, latitude, longitude, score, reasons,
                    sidoCode, sidoName, reason);
        }
    }

    /** scope : "ALL"(전국) 또는 "REGION". 전국이면 sidoCode 는 0. aiSummary·aiReason 은 AI(또는 규칙) 설명 */
    public record Recommendations(int sidoCode, Integer gugunCode, int people, List<Pick> items, String scope,
            String aiSummary, boolean aiGenerated) {
    }

    public Summary summary(String roomId, String userId) {
        access.requireMember(roomId, userId);
        List<RoomMember> members = rooms.listMembers(roomId);
        Map<String, TasteProfile> byId = tastes.profiles(members.stream().map(RoomMember::getUserId).toList())
                .stream().collect(Collectors.toMap(p -> p.userId().toLowerCase(), Function.identity()));
        List<Member> out = new ArrayList<>();
        List<Map<TasteAxis, Integer>> scores = new ArrayList<>();
        for (RoomMember m : members) {
            TasteProfile p = byId.get(m.getUserId().toLowerCase());
            out.add(p == null
                    ? new Member(m.getUserId(), m.getUserName(), false, null, List.of(), null)
                    : new Member(m.getUserId(), m.getUserName(), true, p.typeName(), p.tags(), p.scores()));
            if (p != null) {
                scores.add(toAxes(p.scores()));
            }
        }
        GroupTaste.Result group = GroupTaste.of(scores);
        return new Summary(out, group, GroupTaste.keyed(group.means()), mapper.topWishSido(roomId));
    }

    /** 컨트롤러용 : sidoCode 가 ALL 이거나 scope=all 이면 전국, 비어 있으면 방 찜이 가장 많은 시도 */
    public Recommendations recommend(String roomId, String userId, String sidoParam, String scope, Integer gugunCode) {
        boolean all = "all".equalsIgnoreCase(scope == null ? "" : scope.trim())
                || "ALL".equalsIgnoreCase(sidoParam == null ? "" : sidoParam.trim());
        if (all) {
            return recommendAll(roomId, userId);
        }
        Integer sido = null;
        if (sidoParam != null && !sidoParam.isBlank()) {
            try {
                sido = Integer.valueOf(sidoParam.trim());
            } catch (NumberFormatException e) {
                throw ApiException.badRequest("추천받을 지역(시도)을 골라 주세요.");
            }
        }
        return recommend(roomId, userId, sido, gugunCode);
    }

    public Recommendations recommend(String roomId, String userId, Integer sidoCode, Integer gugunCode) {
        Summary s = summary(roomId, userId);
        int sido = sidoCode != null ? sidoCode : s.defaultSido() != null ? s.defaultSido() : 0;
        if (sido <= 0) {
            throw ApiException.badRequest("추천받을 지역(시도)을 골라 주세요.");
        }
        Map<Integer, String> names = sidoNames();
        List<Pick> scored = score(mapper.candidates(roomId, sido, gugunCode, CANDIDATES_PER_TYPE), s.group().means(), names);
        List<Pick> picks = select(scored, s.group().means(), roomId, Integer.MAX_VALUE);
        return withAi(roomId, sido + "-" + gugunCode, s, picks, sido, gugunCode, "REGION");
    }

    /** 전국 추천 : 시도마다 후보를 고르게 뽑아 점수를 매기고, 시도당 최대 PER_SIDO 곳으로 총 RECOMMEND 곳 */
    public Recommendations recommendAll(String roomId, String userId) {
        Summary s = summary(roomId, userId);
        Map<Integer, String> names = sidoNames();
        List<Integer> codes = new ArrayList<>(names.keySet());
        List<Pick> scored = codes.isEmpty() ? List.of()
                : score(mapper.candidatesNationwide(roomId, codes, NATIONWIDE_PER_TYPE_CANDIDATES), s.group().means(), names);
        List<Pick> picks = select(scored, s.group().means(), roomId, PER_SIDO);
        return withAi(roomId, "ALL", s, picks, 0, null, "ALL");
    }

    private Map<Integer, String> sidoNames() {
        Map<Integer, String> out = new LinkedHashMap<>();
        List<Map<String, Object>> rows = mapper.sidoNames();
        if (rows != null) {
            for (Map<String, Object> row : rows) {
                Object code = row.get("code");
                Object name = row.get("name");
                if (code instanceof Number n && name != null) {
                    out.put(n.intValue(), name.toString());
                }
            }
        }
        return out;
    }

    private static List<Pick> score(List<Attraction> candidates, Map<TasteAxis, Integer> means, Map<Integer, String> names) {
        List<Pick> scored = new ArrayList<>();
        for (Attraction a : candidates) {
            Map<TasteAxis, Integer> f = TasteFeatures.of(a);
            double score = GroupTaste.match(means, f);
            scored.add(new Pick(a.getNo(), a.getTitle(), a.getAddr1(), a.getFirstImage1(), a.getContentTypeId(),
                    a.getLatitude(), a.getLongitude(), Math.round(score * 100) / 100.0, GroupTaste.reasons(means, f),
                    a.getAreaCode(), a.getAreaCode() == null ? null : names.get(a.getAreaCode()), null));
        }
        return scored;
    }

    /**
     * 점수 높은 순 (같으면 이유가 많은 순, 그다음은 방마다 다르게 섞은 순서 — 번호 순이면 늘 같은 곳만 나온다),
     * 유형마다 PER_TYPE 개까지, 음식점은 먹방 취향만큼, 시도마다 perSido 곳까지
     */
    static List<Pick> select(List<Pick> scored, Map<TasteAxis, Integer> means, String roomId, int perSido) {
        int seed = roomId.hashCode();
        List<Pick> sorted = new ArrayList<>(scored);
        sorted.sort(Comparator.comparingDouble(Pick::score).reversed()
                .thenComparing(p -> -p.reasons().size())
                .thenComparingInt(p -> Integer.hashCode(p.no() * 31 + seed) * 0x9E3779B1));
        int foodCap = restaurantQuota(means.getOrDefault(TasteAxis.FOOD, 0));
        Map<Integer, Integer> perType = new HashMap<>();
        Map<Integer, Integer> bySido = new HashMap<>();
        List<Pick> picks = new ArrayList<>();
        for (Pick p : sorted) {
            if (picks.size() >= RECOMMEND) {
                break;
            }
            int sido = p.sidoCode() == null ? 0 : p.sidoCode();
            if (bySido.getOrDefault(sido, 0) >= perSido) {
                continue;
            }
            int type = p.contentTypeId() == null ? 0 : p.contentTypeId();
            if (perType.getOrDefault(type, 0) >= (type == TasteFeatures.FOOD ? foodCap : PER_TYPE)) {
                continue;
            }
            perType.merge(type, 1, Integer::sum);
            bySido.merge(sido, 1, Integer::sum);
            picks.add(p);
        }
        return picks;
    }

    private Recommendations withAi(String roomId, String regionKey, Summary s, List<Pick> picks, int sido,
            Integer gugun, String scope) {
        List<TasteAiExplainer.PlaceInfo> places = picks.stream()
                .map(p -> new TasteAiExplainer.PlaceInfo(p.no(), p.title(), p.sidoName(), p.reasons())).toList();
        TasteAiExplainer.Explanation ex = explainer.explain(roomId, regionKey, s.group(), places);
        List<Pick> out = picks.stream().map(p -> p.withAiReason(ex.reasons().get(p.no()))).toList();
        return new Recommendations(sido, gugun, s.group().count(), out, scope, ex.summary(), ex.ai());
    }

    private static Map<TasteAxis, Integer> toAxes(Map<String, Integer> keyed) {
        Map<TasteAxis, Integer> m = new LinkedHashMap<>();
        for (TasteAxis a : TasteAxis.values()) {
            m.put(a, keyed.getOrDefault(a.key(), 0));
        }
        return m;
    }
}
