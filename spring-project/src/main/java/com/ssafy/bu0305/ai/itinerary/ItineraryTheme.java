package com.ssafy.bu0305.ai.itinerary;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.ssafy.bu0305.ai.itinerary.CandidatePool.Candidate;

/** 요청 스타일에 나온 테마를 검색어·관광지 유형으로 바꾼다. 여러 테마 중 하나에 맞으면 테마 장소다. */
record ItineraryTheme(List<String> keywords, List<Integer> types) {

    private record Theme(List<String> cues, List<String> keywords, List<Integer> types) {
        boolean requested(String style) {
            return cues.stream().anyMatch(style::contains);
        }
    }

    private static final List<String> FOOD_CUES = List.of("맛집", "먹거리", "먹방", "먹부림", "미식", "식도락");

    private static final List<Theme> THEMES = List.of(
            new Theme(List.of("바다", "해변", "해수욕장", "해안", "오션뷰"),
                    List.of("바다", "해변", "해수욕장", "해안", "등대", "포구", "해양", "해맞이"), List.of()),
            new Theme(List.of("자연", "등산", "산 위주", "산 중심", "숲"), List.of("숲", "수목원", "휴양림", "국립공원", "둘레길", "계곡", "폭포", "등산로"), List.of()),
            new Theme(List.of("역사", "문화"), List.of("고궁", "한옥", "사찰", "문화재", "유적", "고분"), List.of(14)),
            new Theme(FOOD_CUES, List.of("시장", "먹거리", "음식거리"), List.of()),
            new Theme(List.of("카페"), List.of("카페", "커피"), List.of()),
            new Theme(List.of("액티비티", "레포츠"), List.of("체험", "서핑", "래프팅", "레포츠"), List.of(28)),
            new Theme(List.of("쇼핑"), List.of("시장", "쇼핑"), List.of(38)),
            new Theme(List.of("힐링", "휴식"), List.of("온천", "휴양림", "수목원", "치유", "산책"), List.of()),
            new Theme(List.of("사진", "포토"), List.of("전망대", "포토", "벽화", "해맞이"), List.of()));

    static ItineraryTheme from(String style) {
        Set<String> keywords = new LinkedHashSet<>();
        Set<Integer> types = new LinkedHashSet<>();
        if (style != null) {
            for (Theme theme : THEMES) {
                if (theme.requested(style)) {
                    keywords.addAll(theme.keywords());
                    types.addAll(theme.types());
                }
            }
        }
        return new ItineraryTheme(List.copyOf(keywords), List.copyOf(types));
    }

    /** 먹는 것이 목적인 여행인지 (음식점·카페·시장을 중심으로 짠다) */
    static boolean foodie(String style) {
        // "바다랑 맛집"처럼 맛집이 여러 테마 중 하나일 뿐이면 볼거리와 고르게 짠다
        return style != null && FOOD_CUES.stream().anyMatch(style::contains)
                && (!style.contains("맛집") || THEMES.stream().filter(t -> t.requested(style)).count() == 1);
    }

    boolean active() {
        return !keywords.isEmpty() || !types.isEmpty();
    }

    boolean matches(Candidate c) {
        return types.contains(c.contentTypeId()) || (c.name() != null && keywords.stream().anyMatch(c.name()::contains));
    }

    /** 식사·숙소는 제외하고, 요청 장소를 우선해 테마 밖 관광지는 하루 한 곳만 남긴다. */
    List<ItineraryDraft.Day> limit(List<ItineraryDraft.Day> days, CandidatePool pool, List<String> requested) {
        if (!active()) {
            return days;
        }
        Map<Integer, Candidate> byNo = new HashMap<>();
        pool.attractions().forEach(c -> byNo.put(c.attractionNo(), c));
        return days.stream().map(day -> {
            List<ItineraryDraft.Item> outside = day.items().stream().filter(item -> {
                Candidate c = byNo.get(item.attractionNo());
                return c != null && c.contentTypeId() != 39 && c.contentTypeId() != 32 && !matches(c);
            }).toList();
            if (outside.size() <= 1) {
                return day;
            }
            ItineraryDraft.Item keep = outside.stream().filter(item -> requested(requested, item.name()))
                    .findFirst().orElse(outside.getFirst());
            return new ItineraryDraft.Day(day.dayNo(), day.date(), day.weather(),
                    day.items().stream().filter(item -> item.fixedTime() || item == keep || !outside.contains(item)).toList());
        }).toList();
    }

    static boolean requested(List<String> places, String name) {
        String key = DraftWarnings.key(name);
        return places != null && places.stream().map(DraftWarnings::key)
                .anyMatch(place -> !place.isEmpty() && key.contains(place));
    }
}
