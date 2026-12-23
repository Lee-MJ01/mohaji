package com.ssafy.bu0305.ai.tool;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.ssafy.bu0305.ai.tool.RegionFinder.Found;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.RegionKey;
import com.ssafy.bu0305.model.service.RegionService;

/**
 * 말한 장소 이름 하나. full 은 띄어쓰기·괄호를 뺀 이름, bare 는 앞의 지역 이름("경주 불국사")까지 뺀 이름,
 * areas 는 이름 속 지역
 */
record PlaceName(String text, String full, String bare, List<RegionKey> areas) {

    private static final Pattern BRACKET = Pattern.compile("[\\[(（]([^\\])）]*)[\\])）]");
    private static final Pattern SIGNS = Pattern.compile("[^가-힣a-z0-9]+");
    private static final List<Integer> SIGHTS = List.of(12, 14, 28);

    static PlaceName of(String text, RegionService regions) {
        Found found = RegionFinder.parse(null, BRACKET.matcher(text).replaceAll(" "), regions);
        String bare = plain(String.join("", found.rest()));
        String full = plain(text);
        return new PlaceName(text.trim(), full, bare.length() < 2 ? full : bare, found.areas());
    }

    /** DB 에서 찾을 말. 해변과 해수욕장은 같은 곳을 다르게 부르는 말이라 앞부분으로 찾는다 */
    List<String> searchTerms() {
        return Stream.of(full, bare).map(n -> n.endsWith("해변") && n.length() >= 4 ? n.substring(0, n.length() - 2) : n)
                .distinct().toList();
    }

    /** 띄어쓰기·괄호·지역 이름을 빼면 같은 이름이거나, 괄호 안의 다른 이름과 같은지 */
    boolean same(Attraction a) {
        return sameTitle(a) || isSight(a) && nicknames(a.getTitle()).stream().anyMatch(variants(a)::contains);
    }

    /** 이름이 얼마나 같은지 (0 이면 다른 곳). 관광지가 이름이 같은 식당·숙소·상점보다 높다 */
    int score(Attraction a) {
        if (!isSight(a)) {
            // 식당·숙소는 이름만 겹치는 곳이 많아 낱말째 같아야 한다 ("테라로사 커피공장"은 되고 "불국사밀면"은 안 된다)
            return sameTitle(a) ? 60 : hasWholeWord(a.getTitle()) ? 30 : 0;
        }
        int type = 9 - 4 * SIGHTS.indexOf(a.getContentTypeId());
        if (sameTitle(a)) {
            return 100 + type;
        }
        if (same(a)) {
            return 85 + type;
        }
        return hasWholeWord(a.getTitle()) ? 65 + type : plain(a.getTitle()).contains(full) ? 62 + type : 0;
    }

    static boolean isSight(Attraction a) {
        return a.getContentTypeId() != null && SIGHTS.contains(a.getContentTypeId());
    }

    private boolean sameTitle(Attraction a) {
        String title = plain(a.getTitle());
        List<String> names = List.of(title, cut(title, RegionFinder.stem(blank(a.getGugunName()))),
                cut(title, RegionFinder.shortSido(blank(a.getSidoName()))));
        return names.stream().anyMatch(variants(a)::contains);
    }

    /** 말한 이름에서 그 장소의 지역 이름을 뗀 것까지 ("남해독일마을" → 독일마을) */
    private List<String> variants(Attraction a) {
        return List.of(full, bare, cut(full, RegionFinder.stem(blank(a.getGugunName()))),
                cut(full, RegionFinder.shortSido(blank(a.getSidoName()))));
    }

    /** 띄어 쓴 낱말을 이어 붙이면 말한 이름이 되는지 */
    private boolean hasWholeWord(String title) {
        List<String> words = SIGNS.splitAsStream(BRACKET.matcher(title.toLowerCase(Locale.ROOT)).replaceAll(" "))
                .filter(w -> !w.isEmpty()).map(PlaceName::plain).toList();
        for (int i = 0; i < words.size(); i++) {
            String joined = "";
            for (int j = i; j < words.size() && joined.length() < full.length(); j++) {
                joined += words.get(j);
                if (joined.equals(full)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 괄호 안의 다른 이름 : "정송강 유적(식영정·송강정)" → 식영정, 송강정 */
    private static List<String> nicknames(String title) {
        List<String> names = new ArrayList<>();
        Matcher m = BRACKET.matcher(title);
        while (m.find()) {
            Arrays.stream(m.group(1).split("[·,/]")).map(PlaceName::plain).forEach(names::add);
        }
        return names;
    }

    private static String plain(String name) {
        String s = BRACKET.matcher(name.toLowerCase(Locale.ROOT)).replaceAll("");
        return SIGNS.matcher(s).replaceAll("").replace("해수욕장", "해변");
    }

    private static String cut(String title, String region) {
        return !region.isEmpty() && title.startsWith(region) && title.length() - region.length() >= 2
                ? title.substring(region.length()) : title;
    }

    private static String blank(String s) {
        return s == null ? "" : s;
    }
}
