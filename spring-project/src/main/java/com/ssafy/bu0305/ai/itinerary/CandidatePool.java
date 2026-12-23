package com.ssafy.bu0305.ai.itinerary;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.ssafy.bu0305.model.dto.Board;
import com.ssafy.bu0305.model.dto.Hotplace;
import com.ssafy.bu0305.model.dto.News;

/**
 * 일정 후보 자료 묶음. notes 는 가져오지 못한 자료를 사용자에게 알릴 문구("~요").
 * wants 는 종류로 부탁한 곳("애월 카페")마다 그에 맞는 후보 번호.
 */
public record CandidatePool(List<Candidate> attractions, List<Hotplace> hotplaces, List<Board> reviews,
        Map<LocalDate, ItineraryDraft.Weather> weather, List<News> news, List<String> notes,
        Map<String, List<Integer>> wants) {

    public CandidatePool(List<Candidate> attractions, List<Hotplace> hotplaces, List<Board> reviews,
            Map<LocalDate, ItineraryDraft.Weather> weather, List<News> news, List<String> notes) {
        this(attractions, hotplaces, reviews, weather, news, notes, Map.of());
    }

    /** 부탁한 종류의 후보를 맨 앞에 더한다 */
    /** 사용자가 빼 달라고 한 곳은 후보에서 뺀다. 이번에 이름으로 다시 부탁한 곳은 남긴다 */
    CandidatePool without(java.util.Collection<Integer> removed, List<String> places) {
        if (removed == null || removed.isEmpty()) {
            return this;
        }
        return new CandidatePool(attractions.stream().filter(c -> !removed.contains(c.attractionNo())
                || ItineraryTheme.requested(places, c.name())).toList(), hotplaces, reviews, weather, news, notes, wants);
    }

    CandidatePool withWants(Map<String, List<Candidate>> found) {
        if (found.values().stream().allMatch(List::isEmpty)) {
            return this;
        }
        Map<Integer, Candidate> merged = new LinkedHashMap<>();
        Map<String, List<Integer>> nos = new LinkedHashMap<>();
        found.forEach((want, places) -> {
            places.forEach(c -> merged.putIfAbsent(c.attractionNo(), c));
            nos.put(want, places.stream().map(Candidate::attractionNo).toList());
        });
        attractions.forEach(c -> merged.putIfAbsent(c.attractionNo(), c));
        return new CandidatePool(List.copyOf(merged.values()), hotplaces, reviews, weather, news, notes, nos);
    }

    public record Candidate(int attractionNo, String name, int contentTypeId, double lat, double lng,
            Integer gugunCode, String addr, int popularity) {
    }
}
