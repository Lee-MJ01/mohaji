package com.ssafy.bu0305.ai.itinerary;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.ssafy.bu0305.ai.itinerary.CandidatePool.Candidate;

/** 초안 warnings 조립: 같은 장소 이름의 경고 중복 제거, 조용히 빠진 요청 장소 경고 */
final class DraftWarnings {

    private static final Pattern NOT_FOUND = Pattern.compile("^'(.+)'은\\(는\\) 여행지 자료에서 찾지 못했어요$");

    private DraftWarnings() {
    }

    static String key(String name) {
        return name == null ? "" : name.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
    }

    private static boolean isSight(Candidate c) {
        return c.contentTypeId() != 39 && c.contentTypeId() != 32;
    }

    static String notPlaced(String name) {
        return "요청한 '" + name + "'은(는) 일정에 넣지 못했어요";
    }

    /**
     * notes 는 수집 단계 경고("찾지 못했어요" 포함), own 은 파이프라인 자체 경고, missing 은 AI 가 못 넣었다고 한 이름,
     * requested 는 요청 장소 이름.
     */
    static Set<String> build(List<String> notes, List<String> own, List<String> missing, List<String> requested,
            CandidatePool pool, List<ItineraryDraft.Day> days) {
        Set<String> warnings = new LinkedHashSet<>();
        Set<String> warned = new HashSet<>();
        if (notes != null) {
            for (String n : notes) {
                warnings.add(n);
                Matcher m = NOT_FOUND.matcher(n);
                if (m.matches()) {
                    warned.add(key(m.group(1)));
                }
            }
        }
        if (own != null) {
            warnings.addAll(own);
        }
        if (missing != null) {
            for (String name : missing) {
                if (warned.add(key(name))) {
                    warnings.add(notPlaced(name));
                }
            }
        }
        if (requested != null && pool != null && pool.attractions() != null && days != null) {
            Set<Integer> placed = new HashSet<>();
            days.forEach(d -> d.items().forEach(it -> placed.add(it.attractionNo())));
            for (String name : requested) {
                String k = key(name);
                if (k.isEmpty() || warned.contains(k)) {
                    continue;
                }
                List<Candidate> hits = pool.attractions().stream().filter(c -> key(c.name()).contains(k)).toList();
                // 후보는 요청 장소가 맨 앞이다. 관광지를 요청했는데 이름이 비슷한 식당·숙소만 들어갔으면 넣은 것으로 보지 않는다
                if (!hits.isEmpty() && hits.stream().noneMatch(c -> placed.contains(c.attractionNo())
                        && (isSight(c) || !isSight(hits.getFirst())))) {
                    warned.add(k);
                    warnings.add(notPlaced(name));
                }
            }
        }
        return warnings;
    }
}
