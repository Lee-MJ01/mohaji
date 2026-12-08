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

    static final int CANDIDATES = 3000;
    static final int RECOMMEND = 12;
    /** 한 유형이 추천을 다 차지하지 않게 */
    static final int PER_TYPE = 4;

    /** 음식점 몇 곳 : 먹방 쪽이면 4, 반반이면 2, 구경 쪽이면 1 */
    static int restaurantQuota(int foodMean) {
        return foodMean >= GroupTaste.LEAN ? 4 : foodMean <= -GroupTaste.LEAN ? 1 : 2;
    }

    private final RoomAccess access;
    private final TripRoomMapper rooms;
    private final TasteService tastes;
    private final TasteMapper mapper;

    public record Member(String userId, String userName, boolean done, String typeName, List<String> tags,
            Map<String, Integer> scores) {
    }

    public record Summary(List<Member> members, GroupTaste.Result group, Map<String, Integer> groupScores,
            Integer defaultSido) {
    }

    public record Pick(int no, String title, String addr1, String firstImage1, Integer contentTypeId,
            Double latitude, Double longitude, double score, List<String> reasons) {
    }

    public record Recommendations(int sidoCode, Integer gugunCode, int people, List<Pick> items) {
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

    public Recommendations recommend(String roomId, String userId, Integer sidoCode, Integer gugunCode) {
        Summary s = summary(roomId, userId);
        int sido = sidoCode != null ? sidoCode : s.defaultSido() != null ? s.defaultSido() : 0;
        if (sido <= 0) {
            throw ApiException.badRequest("추천받을 지역(시도)을 골라 주세요.");
        }
        Map<TasteAxis, Integer> means = s.group().means();
        List<Pick> scored = new ArrayList<>();
        for (Attraction a : mapper.candidates(roomId, sido, gugunCode, CANDIDATES)) {
            Map<TasteAxis, Integer> f = TasteFeatures.of(a);
            double score = GroupTaste.match(means, f);
            scored.add(new Pick(a.getNo(), a.getTitle(), a.getAddr1(), a.getFirstImage1(), a.getContentTypeId(),
                    a.getLatitude(), a.getLongitude(), Math.round(score * 100) / 100.0, GroupTaste.reasons(means, f)));
        }
        // 점수 높은 순 (같으면 이유가 많은 순, 그다음은 방마다 다르게 섞은 순서 — 번호 순이면 늘 같은 곳만 나온다),
        // 유형마다 PER_TYPE 개까지, 음식점은 먹방 취향만큼
        int seed = roomId.hashCode();
        scored.sort(Comparator.comparingDouble(Pick::score).reversed()
                .thenComparing(p -> -p.reasons().size())
                .thenComparingInt(p -> Integer.hashCode(p.no() * 31 + seed) * 0x9E3779B1));
        int foodCap = restaurantQuota(means.getOrDefault(TasteAxis.FOOD, 0));
        Map<Integer, Integer> perType = new HashMap<>();
        List<Pick> picks = new ArrayList<>();
        for (Pick p : scored) {
            if (picks.size() >= RECOMMEND) {
                break;
            }
            int type = p.contentTypeId() == null ? 0 : p.contentTypeId();
            int used = perType.merge(type, 1, Integer::sum);
            if (used <= (type == TasteFeatures.FOOD ? foodCap : PER_TYPE)) {
                picks.add(p);
            }
        }
        return new Recommendations(sido, gugunCode, s.group().count(), picks);
    }

    private static Map<TasteAxis, Integer> toAxes(Map<String, Integer> keyed) {
        Map<TasteAxis, Integer> m = new LinkedHashMap<>();
        for (TasteAxis a : TasteAxis.values()) {
            m.put(a, keyed.getOrDefault(a.key(), 0));
        }
        return m;
    }
}
