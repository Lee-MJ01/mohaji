package com.ssafy.bu0305.ai.tool;

import java.util.List;
import java.util.regex.Pattern;

import com.ssafy.bu0305.model.dto.Gugun;
import com.ssafy.bu0305.model.service.RegionService;

/** "여수", "전남 여수시", "경북"처럼 말한 지역을 시도·구군 코드로 바꾼다 (AI 도구 공용) */
final class RegionFinder {

    /** 구군까지 못 찾으면 gugunCode 는 null */
    record Area(int sidoCode, Integer gugunCode) {
    }

    private static final Pattern SPLIT = Pattern.compile("[\\s,/·]+");

    private RegionFinder() {
    }

    /** 못 찾거나 이름이 겹쳐("고성", "중구") 하나로 정할 수 없으면 null */
    static Area find(String region, RegionService regions) {
        if (region == null || region.isBlank()) {
            return null;
        }
        String[] tokens = SPLIT.split(region.trim());
        Integer sidoCode = AiToolSupport.matchSidoCode(tokens[0], regions.getSidos());
        if (sidoCode != null && tokens.length == 1 && !tokens[0].matches(".{2,}[시군구]")) {
            return new Area(sidoCode, null);
        }
        List<Gugun> guguns = regions.getAllGuguns();
        for (int i = tokens.length - 1; i >= 0; i--) {
            Gugun found = findGugun(tokens[i], sidoCode, guguns);
            if (found != null) {
                return new Area(found.getSidoCode(), found.getGugunCode());
            }
        }
        return sidoCode == null ? null : new Area(sidoCode, null);
    }

    /** 이름이 같거나(여수시) 시·군·구만 뺀(여수) 구군. sidoCode 가 있으면 그 시도 안에서만, 둘 이상이면 null */
    static Gugun findGugun(String word, Integer sidoCode, List<Gugun> guguns) {
        if (word == null || word.length() < 2) {
            return null;
        }
        List<Gugun> found = guguns.stream()
                .filter(g -> sidoCode == null || sidoCode.equals(g.getSidoCode()))
                .filter(g -> g.getGugunName() != null && (g.getGugunName().equals(word) || stem(g.getGugunName()).equals(word)))
                .toList();
        return found.size() == 1 ? found.getFirst() : null;
    }

    private static String stem(String name) {
        return name.length() >= 3 && name.matches(".*[시군구]") ? name.substring(0, name.length() - 1) : name;
    }
}
