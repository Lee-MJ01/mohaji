package com.ssafy.bu0305.ai.tool;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.ssafy.bu0305.model.dto.Gugun;
import com.ssafy.bu0305.model.dto.RegionKey;
import com.ssafy.bu0305.model.dto.Sido;
import com.ssafy.bu0305.model.service.RegionService;
import com.ssafy.bu0305.util.TtlCache;

/** "여수", "전남 여수시", "경북"처럼 말한 지역을 시도·구군 코드로 바꾼다 (AI 도구 공용) */
final class RegionFinder {

    /** 구군까지 못 찾으면 gugunCode 는 null */
    record Area(int sidoCode, Integer gugunCode) {
    }

    /**
     * 말에서 찾은 지역. areas 가 둘 이상이면 이름이 겹치는 곳("고성")이고 names 는 "강원 고성군" 같은 이름,
     * rest 는 지역이 아닌 나머지 말("황리단길", "애월", "카페")
     */
    record Found(List<RegionKey> areas, List<String> names, List<String> rest) {
    }

    private record Regions(List<Sido> sidos, List<Gugun> guguns) {
    }

    /** 구 이름과 같지만 찾는 것을 뜻하는 낱말 (수영구, 연수구, 사상구) */
    private static final Set<String> NOT_REGION = Set.of("수영", "연수", "사상");
    private static final Pattern SPLIT = Pattern.compile("[^가-힣a-zA-Z0-9]+");
    /** 지역 목록은 바뀌지 않아 한 시간 동안 다시 읽지 않는다 (DB 가 멀어 왕복이 느리다) */
    private static final TtlCache<RegionService, Regions> CACHE = new TtlCache<>(Duration.ofHours(1), 4);

    private RegionFinder() {
    }

    /** 못 찾거나 이름이 겹쳐("고성", "중구") 하나로 정할 수 없으면 null */
    static Area find(String region, RegionService service) {
        List<RegionKey> areas = parse(region, null, service).areas();
        return areas.size() == 1 ? new Area(areas.getFirst().sidoCode(), areas.getFirst().gugunCode()) : null;
    }

    /** region 에서 지역을 찾고, 모자라면 keyword 속 지역 이름("여수 카페")도 쓴다 */
    static Found parse(String region, String keyword, RegionService service) {
        List<String> tokens = tokens(region);
        List<String> words = tokens(keyword);
        if (tokens.isEmpty() && words.isEmpty()) {
            return new Found(List.of(), List.of(), List.of());
        }
        Regions all = CACHE.get(service, () -> new Regions(service.getSidos(), service.getAllGuguns()),
                r -> !r.sidos().isEmpty() && !r.guguns().isEmpty());

        Integer sido = tokens.isEmpty() ? null : AiToolSupport.matchSidoCode(tokens.getFirst(), all.sidos());
        for (String w : Stream.concat(tokens.stream(), words.stream()).toList()) {
            if (sido == null && isSidoName(w)) {
                sido = AiToolSupport.matchSidoCode(w, all.sidos());
            }
        }
        List<Gugun> guguns = List.of();
        for (int i = tokens.size() - 1; i >= 0 && guguns.isEmpty(); i--) {
            guguns = guguns(tokens.get(i), sido, all);
        }
        for (int i = 0; i < words.size() && guguns.isEmpty(); i++) {
            guguns = NOT_REGION.contains(words.get(i)) ? List.of() : guguns(words.get(i), sido, all);
        }

        List<RegionKey> areas = guguns.isEmpty() ? sido == null ? List.of() : List.of(new RegionKey(sido, null))
                : guguns.stream().map(g -> new RegionKey(g.getSidoCode(), g.getGugunCode())).toList();
        List<String> names = guguns.stream().map(g -> all.sidos().stream()
                .filter(s -> s.getSidoCode() == g.getSidoCode()).map(s -> shortSido(s.getSidoName()) + " ")
                .findFirst().orElse("") + g.getGugunName()).toList();

        List<String> rest = new ArrayList<>(tokens);
        rest.replaceAll(t -> t.matches(".{2,}[읍면]") ? t.substring(0, t.length() - 1) : t); // 애월읍 → 애월
        rest.addAll(words);
        String gugunName = guguns.isEmpty() ? null : guguns.getFirst().getGugunName();
        rest.removeIf(t -> gugunName != null && isGugun(t, gugunName) || !areas.isEmpty() && isSidoName(t)
                && Integer.valueOf(areas.getFirst().sidoCode()).equals(AiToolSupport.matchSidoCode(t, all.sidos())));
        return new Found(areas, names, rest);
    }

    private static List<String> tokens(String text) {
        return text == null ? List.of() : SPLIT.splitAsStream(text.trim()).filter(t -> !t.isEmpty()).toList();
    }

    /** 이름이 같거나(여수시) 시·군·구만 뺀(여수) 구군. 시도를 알면 그 안에서만. "제주"는 제주시가 아니라 제주도다 */
    private static List<Gugun> guguns(String word, Integer sidoCode, Regions all) {
        if (word.length() < 2 || isSidoName(word) && !word.endsWith("시")
                && Objects.equals(sidoCode, AiToolSupport.matchSidoCode(word, all.sidos()))) {
            return List.of();
        }
        return all.guguns().stream()
                .filter(g -> sidoCode == null || sidoCode.equals(g.getSidoCode()))
                .filter(g -> g.getGugunName() != null && isGugun(word, g.getGugunName())).toList();
    }

    private static boolean isGugun(String word, String gugunName) {
        return word.equals(gugunName) || word.equals(stem(gugunName));
    }

    /** "부산", "부산시", "경상남도", "경남" (부산역·대구탕 같은 말은 아니다) */
    private static boolean isSidoName(String word) {
        return word.matches("(서울|부산|대구|인천|광주|대전|울산|세종)(시|특별시|광역시|특별자치시)?"
                + "|(경기|강원|제주)(도|특별자치도)?|제주시|[경충]상?청?[남북]도?|전라?[남북]도?|전북특별자치도");
    }

    static String stem(String name) {
        return name.length() >= 3 && name.matches(".*[시군구]") ? name.substring(0, name.length() - 1) : name;
    }

    /** 경상남도 → 경남, 강원특별자치도 → 강원 */
    static String shortSido(String name) {
        return name.matches("..[남북]도") ? "" + name.charAt(0) + name.charAt(2) : name.substring(0, Math.min(2, name.length()));
    }
}
