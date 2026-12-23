package com.ssafy.bu0305.ai.tool;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import com.ssafy.bu0305.config.RouteProperties;
import com.ssafy.bu0305.exception.ExternalApiException;
import com.ssafy.bu0305.external.KakaoLocalClient;
import com.ssafy.bu0305.external.KakaoLocalClient.LocalPlace;
import com.ssafy.bu0305.external.KakaoLocalClient.NearPlace;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.Gugun;
import com.ssafy.bu0305.model.dto.SearchCondition;
import com.ssafy.bu0305.model.dto.Sido;
import com.ssafy.bu0305.model.service.AttractionService;
import com.ssafy.bu0305.model.service.RegionService;
import com.ssafy.bu0305.util.GeoUtil;
import com.ssafy.bu0305.util.TtlCache;

import lombok.RequiredArgsConstructor;

/**
 * 말한 장소 이름을 좌표로 바꾼다 (이동 시간·주차 도구 공용).
 * <ul>
 * <li>시·군·구 이름("강릉", "강원 고성군") : 시청·군청·구청. 구는 "해운대구"처럼 구까지 말했을 때만 — "해운대"는 장소로 찾는다</li>
 * <li>시도 이름("부산", "제주") : 여행자가 드나드는 대표 역·공항 ({@link #SIDO_HUB})</li>
 * <li>그 밖("서울역", "성산일출봉") : 카카오 검색에서 역·관광지·공공기관을 가게보다 먼저, 없으면 우리 관광지 DB</li>
 * </ul>
 * 같은 이름이 멀리 떨어진 여러 곳이면 고르지 않고 후보를 돌려준다 (가게는 후보에 넣지 않는다).
 */
@Component
@RequiredArgsConstructor
class PlaceFinder {

    /** 찾은 지점. area 는 지역 이름을 대표 지점으로 바꿔 잡은 것, note 는 사용자에게 밝힐 말(없으면 null) */
    record Spot(String name, double lat, double lng, Integer sidoCode, String region1, String region2, String addr,
            boolean area, String note) {

        /** 화면·답변용 : "불국사 (경북 경주시)" */
        String label() {
            String region = region();
            return region.isEmpty() ? name : name + " (" + region + ")";
        }

        /** 다시 물을 때 쓸 수 있는 이름 : "경북 경주시 불국사" */
        String fullName() {
            return (region() + " " + name).strip();
        }

        double km(Spot o) {
            return GeoUtil.km(lat, lng, o.lat, o.lng);
        }

        Spot noted(boolean area, String note) {
            return new Spot(name, lat, lng, sidoCode, region1, region2, addr, area, note);
        }

        private String region() {
            return ((region1 == null ? "" : region1) + " " + (region2 == null ? "" : region2)).strip();
        }
    }

    /** 하나로 정해지면 spot. 이름이 겹치면 candidates(다시 부를 이름)와 좌표를 아는 options. 못 찾으면 message 만 */
    record Found(Spot spot, List<Spot> options, List<String> candidates, String message) {

        static Found of(Spot spot) {
            return new Found(spot, List.of(), List.of(), null);
        }

        static Found missing(String message) {
            return new Found(null, List.of(), List.of(), message);
        }
    }

    /** gugun 이 null 이면 시도 전체 */
    private record Area(int sidoCode, String gugun) {
    }

    static final String UNAVAILABLE = "지금은 장소 위치를 확인하지 못했어요.";
    private static final int MAX_NAME = 50;
    private static final int SEARCH_SIZE = 15;
    private static final int MAX_CANDIDATES = 6;
    /** 이 거리 안의 같은 이름은 한 곳으로 본다 ("강남역 2호선"과 "강남역 신분당선") */
    static final double SAME_PLACE_KM = 10;

    /** 시도 이름만 말했을 때의 대표 지점 (시도코드 → 카카오에서 찾을 이름) */
    static final Map<Integer, String> SIDO_HUB = Map.ofEntries(Map.entry(1, "서울역"), Map.entry(2, "인천역"),
            Map.entry(3, "대전역"), Map.entry(4, "동대구역"), Map.entry(5, "광주송정역"), Map.entry(6, "부산역"),
            Map.entry(7, "태화강역"), Map.entry(8, "세종특별자치시청"), Map.entry(31, "수원역"), Map.entry(32, "강릉역"),
            Map.entry(33, "오송역"), Map.entry(34, "천안아산역"), Map.entry(35, "경주역"), Map.entry(36, "창원중앙역"),
            Map.entry(37, "전주역"), Map.entry(38, "순천역"), Map.entry(39, "제주국제공항"));
    /** "서울역"·"제주공항"이 시도로 잡히지 않게 시도 이름 전체가 맞을 때만. "제주시"는 시도가 아니라 시다 */
    private static final Pattern SIDO_WORD = Pattern.compile("(서울|인천|대전|대구|광주|부산|울산|세종)(특별시|광역시|특별자치시|시)?"
            + "|(경기|강원|제주)(도|특별자치도)?|(충청|전라|경상)[남북]도|충[남북]|전남|경[남북]|전북(특별자치도)?");
    private static final Set<String> FILLER = Set.of("시내", "도심", "근처", "주변", "쪽", "일대");

    /** 카카오 분류 코드 : 지하철역, 관광명소, 문화시설, 공공기관 */
    private static final Set<String> PLACE_GROUPS = Set.of("SW8", "AT4", "CT1", "PO3");
    private static final Pattern PLACE_PATH = Pattern.compile("기차|철도|지하철|공항|터미널|여객|항구|관광,명소|시장|대학교|농장,목장");
    private static final Pattern STATION_PATH = Pattern.compile("기차|철도|지하철");
    private static final Pattern SHOP_PATH = Pattern.compile("음식점|유흥|주차장|주유|충전소|정류장|여행사|렌터카|입출구|부동산서비스|서비스,산업(?! > 축산업)|가정,생활 > (?!시장)");
    /** 같은 이름의 가게는 이 거리 안에서만 한 곳으로 본다 */
    private static final double SAME_SHOP_KM = 0.3;
    /** 이름 앞부분만 맞아도 볼 관광지 유형 ("해운대" → 해운대 관광특구) : 관광지·문화시설 */
    private static final Set<Integer> SIGHT_TYPES = Set.of(12, 14);

    private final KakaoLocalClient kakao;
    private final RouteProperties props;
    private final RegionService regions;
    private final AttractionService attractions;

    /** 장소는 움직이지 않는다 (하루). 못 찾은 것은 캐시하지 않는다 */
    private final TtlCache<String, Found> cache = new TtlCache<>(Duration.ofHours(24), 1000);

    Found find(String name) {
        String text = name == null ? "" : name.strip();
        if (text.isEmpty() || text.length() > MAX_NAME) {
            return Found.missing("장소 이름을 알려 주세요.");
        }
        return cache.get(text, () -> lookup(text), f -> f.spot() != null || !f.candidates().isEmpty());
    }

    private Found lookup(String text) {
        List<Sido> sidos = regions.getSidos();
        List<Gugun> guguns = regions.getAllGuguns();
        List<String> words = new ArrayList<>(Arrays.stream(text.split("[\\s,]+")).filter(w -> !w.isBlank()).toList());
        if (words.size() > 1) {
            words.removeIf(FILLER::contains);
        }
        String query = String.join(" ", words);
        // 앞에서부터 지역 이름을 떼어 낸다 : "강원 강릉 경포대" → [강릉시] + 경포대
        List<Area> areas = List.of();
        while (!words.isEmpty()) {
            List<Area> next = match(words.getFirst(), areas, sidos, guguns);
            if (next.isEmpty()) {
                break;
            }
            areas = next;
            words.removeFirst();
        }
        if (!words.isEmpty()) {
            return place(query, words, areas, sidos);
        }
        if (areas.isEmpty()) {
            return Found.missing("장소 이름을 알려 주세요.");
        }
        if (areas.size() > 1) {
            List<String> names = areas.stream().map(a -> name(a, sidos)).toList();
            return new Found(null, List.of(), names, overlap(text));
        }
        return region(text, areas.getFirst(), sidos);
    }

    // ------------------------------------------------------------------ 지역 이름

    /** 낱말에 맞는 시도·시군구 전부. within 이 있으면 그 시도 안에서만 */
    private static List<Area> match(String word, List<Area> within, List<Sido> sidos, List<Gugun> guguns) {
        List<Area> out = new ArrayList<>();
        if (within.isEmpty() && SIDO_WORD.matcher(word).matches()) {
            Integer code = AiToolSupport.matchSidoCode(word, sidos);
            if (code != null) {
                out.add(new Area(code, null));
            }
        }
        for (Gugun g : guguns) {
            boolean inside = within.isEmpty()
                    || within.stream().anyMatch(a -> a.gugun() == null && a.sidoCode() == g.getSidoCode());
            // "제주"는 제주도, "세종"은 세종시로 충분하다 (같은 시도의 시까지 겹친 이름으로 치지 않는다)
            boolean covered = out.stream().anyMatch(a -> a.gugun() == null && a.sidoCode() == g.getSidoCode());
            if (inside && !covered && sameGugun(g.getGugunName(), word)) {
                out.add(new Area(g.getSidoCode(), g.getGugunName()));
            }
        }
        return out;
    }

    /** 시·군은 "강릉"으로도, 구는 "중구"·"해운대구"처럼 구까지 말해야 */
    private static boolean sameGugun(String gugun, String word) {
        return gugun != null && (gugun.equals(word)
                || gugun.length() >= 3 && gugun.matches(".*[시군]") && gugun.substring(0, gugun.length() - 1).equals(word));
    }

    private Found region(String text, Area area, List<Sido> sidos) {
        String sido = shortSido(sidoName(area.sidoCode(), sidos));
        List<Area> inSido = List.of(new Area(area.sidoCode(), null));
        boolean whole = area.gugun() == null;
        LocalPlace p;
        try {
            if (whole) {
                p = named(SIDO_HUB.get(area.sidoCode()), SIDO_HUB.get(area.sidoCode()), inSido, sidos);
            } else {
                p = named(sido + " " + area.gugun() + "청", area.gugun() + "청", inSido, sidos);
                String stem = area.gugun().substring(0, area.gugun().length() - 1);
                if (p == null && stem.length() >= 2) { // 지금은 없는 시(마산시 등)는 그 이름의 역. 아무 관광지로 가지 않는다
                    p = named(sido + " " + stem + "역", stem + "역", inSido, sidos);
                }
            }
        } catch (ExternalApiException e) {
            return Found.missing(UNAVAILABLE);
        }
        if (p == null) {
            return Found.missing("'" + text + "' 기준 지점을 찾지 못했어요. 역이나 장소 이름으로 말하면 찾을 수 있어요.");
        }
        boolean wide = whole && area.sidoCode() > 30 && area.sidoCode() != 39;
        return Found.of(spot(p, sidos).noted(true, "'" + text + "' 기준 지점 : " + p.name() + "."
                + (wide ? " 넓은 지역이라 시·군에 따라 시간이 많이 달라요." : "")));
    }

    /** 이름이 꼭 맞는 역·공항·청사 (가게 아님). "담양군청 본관동"처럼 나뉜 청사는 꼭 맞는 곳이 없을 때만. 없으면 null */
    private LocalPlace named(String query, String name, List<Area> areas, List<Sido> sidos) {
        List<LocalPlace> list = search(query, areas, sidos);
        String q = norm(name);
        return list.stream().filter(p -> rank(p, q, List.of(name)) == SAME_PLACE).findFirst()
                .orElseGet(() -> list.stream().filter(p -> "PO3".equals(p.group()) && List.of(p.name().split(" ")).contains(name))
                        .findFirst().orElse(null));
    }

    // ------------------------------------------------------------------ 역·관광지·가게 이름

    private Found place(String query, List<String> words, List<Area> areas, List<Sido> sidos) {
        String q = norm(String.join("", words));
        List<LocalPlace> list = List.of();
        boolean failed = false;
        try {
            list = search(query, areas, sidos);
            if (list.isEmpty() && !areas.isEmpty()) {
                list = search(String.join(" ", words), areas, sidos);
            }
        } catch (ExternalApiException e) {
            failed = true;
        }
        int best = list.stream().mapToInt(p -> rank(p, q, words)).min().orElse(UNRELATED);
        if (best >= PLACE_WORDS) { // 카카오에 이름이 맞는 관광지·역이 없으면 우리 관광지, 그다음 별칭
            List<Spot> stored = apart(stored(q, words, areas), SAME_PLACE_KM);
            if (!stored.isEmpty()) {
                return pick(query, stored);
            }
            // 이름은 달라도 카카오가 (딸린 주차장 말고) 맨 앞에 준 곳이 관광지면 별칭으로 본다 ("남산타워" → N서울타워)
            LocalPlace head = list.stream().filter(p -> !"PK6".equals(p.group())).findFirst().orElse(null);
            if (head != null && rank(head, q, words) == OTHER_PLACE) {
                Spot first = spot(head, sidos);
                Spot alias = list.stream().filter(p -> "AT4".equals(p.group())).map(p -> spot(p, sidos))
                        .filter(s -> s.km(first) <= 1).findFirst().orElse(first);
                return Found.of(renamed(query, alias));
            }
        }
        List<Spot> top = list.stream().filter(p -> rank(p, q, words) == best).map(p -> spot(p, sidos)).toList();
        return switch (best) {
            case SAME_PLACE -> pick(query, apart(top, SAME_PLACE_KM));
            case PLACE_PREFIX -> Found.of(top.getFirst());
            case PLACE_WORDS -> Found.of(renamed(query, top.getFirst()));
            case SAME_SHOP, SHOP_WORDS -> {
                List<Spot> shops = apart(top, SAME_SHOP_KM);
                yield shops.size() == 1
                        ? Found.of(shops.getFirst().noted(false, "'" + query + "' 이름의 관광지나 역은 없어 " + shops.getFirst().label() + " 기준으로 봤어요."))
                        : Found.missing("'" + query + "' 이름이 들어간 가게가 여러 곳이라 하나로 정하지 못했어요. 지역이나 지점 이름까지 알면 찾을 수 있어요.");
            }
            default -> Found.missing(failed ? UNAVAILABLE : "'" + query + "' 위치를 찾지 못했어요. 지역 이름을 붙이면 찾기 쉬워요.");
        };
    }

    private static Spot renamed(String query, Spot s) {
        return s.noted(false, "'" + query + "' 이름 그대로는 없어 " + s.name() + " 기준으로 봤어요.");
    }

    private static Found pick(String query, List<Spot> spots) {
        if (spots.size() == 1) {
            return Found.of(spots.getFirst());
        }
        return new Found(null, spots, spots.stream().map(Spot::fullName).distinct().limit(MAX_CANDIDATES).toList(), overlap(query));
    }

    // 이름이 얼마나 맞는지 (작을수록 먼저). 역·관광지가 같은 이름의 가게보다 앞선다
    private static final int SAME_PLACE = 0;
    private static final int PLACE_PREFIX = 1;
    private static final int PLACE_WORDS = 2;
    private static final int SAME_SHOP = 3;
    private static final int SHOP_WORDS = 4;
    private static final int OTHER_PLACE = 5;
    private static final int UNRELATED = 6;

    private static int rank(LocalPlace p, String q, List<String> words) {
        String path = p.path() == null ? "" : p.path();
        boolean shop = SHOP_PATH.matcher(path).find();
        boolean place = !shop && (p.group() != null && PLACE_GROUPS.contains(p.group()) || PLACE_PATH.matcher(path).find());
        boolean station = place && ("SW8".equals(p.group()) || STATION_PATH.matcher(path).find());
        if (sameName(p.name(), q, shortSido(p.region1()), p.region2())
                || station && norm(p.name().split(" ")[0]).equals(q)) { // "강남역 2호선"
            return shop ? SAME_SHOP : SAME_PLACE;
        }
        String n = norm(p.name());
        if (place && !"PO3".equals(p.group()) && n.startsWith(q)) { // "해운대" → 해운대해수욕장
            return PLACE_PREFIX;
        }
        String all = n + norm(p.addr());
        List<String> parts = words.stream().map(PlaceFinder::norm).filter(w -> !w.isEmpty()).toList();
        if (parts.stream().allMatch(all::contains) && parts.stream().anyMatch(n::contains)) {
            return place ? PLACE_WORDS : SHOP_WORDS;
        }
        return place ? OTHER_PLACE : UNRELATED;
    }

    /** 이름이 같거나 앞에 지역 이름만 붙은 곳 : "경주 불국사", "대구광역시 서구청" ("달서구청"은 서구청이 아니다) */
    private static boolean sameName(String name, String q, String sido, String gugun) {
        String n = norm(name);
        if (!n.endsWith(q)) {
            return false;
        }
        String front = n.substring(0, n.length() - q.length());
        if (sido != null && front.startsWith(sido)) {
            front = front.substring(sido.length()).replaceFirst("^(특별시|광역시|특별자치시|특별자치도|도)", "");
        }
        return front.isEmpty() || gugun != null && sameGugun(gugun.split(" ")[0], front);
    }

    /** 카카오 키워드 검색 (areas 안의 곳만). 잠깐의 실패가 있어 한 번 더 시도한다 */
    private List<LocalPlace> search(String query, List<Area> areas, List<Sido> sidos) {
        if (!props.live()) {
            throw new ExternalApiException(UNAVAILABLE);
        }
        List<LocalPlace> list;
        try {
            list = kakao.search(query, null, null, null, SEARCH_SIZE, props.kakaoKey());
        } catch (ExternalApiException e) {
            list = kakao.search(query, null, null, null, SEARCH_SIZE, props.kakaoKey());
        }
        return list.stream().filter(p -> inside(sidoCode(p, sidos), p.region2(), areas)).toList();
    }

    /** 카카오 주소의 시도코드. 광주와 전남은 합쳐져 "전남광주통합특별시"로 오니(2026-12 실측) 구가 있으면 광주, 시·군이면 전남 */
    private static Integer sidoCode(LocalPlace p, List<Sido> sidos) {
        if (p.region1() != null && p.region1().startsWith("전남광주")) {
            return p.region2() != null && p.region2().endsWith("구") ? 5 : 38;
        }
        return AiToolSupport.matchSidoCode(p.region1(), sidos);
    }

    private static boolean inside(Integer sidoCode, String region2, List<Area> areas) {
        return areas.isEmpty() || areas.stream().anyMatch(a -> sidoCode != null && a.sidoCode() == sidoCode
                && (a.gugun() == null || region2 != null && region2.startsWith(a.gugun())));
    }

    /** 우리 관광지 : 이름이 같거나 지역 이름만 앞에 붙은 곳, 없으면 이름으로 시작하는 관광지 하나 */
    private List<Spot> stored(String q, List<String> words, List<Area> areas) {
        List<Spot> found = stored(String.join(" ", words), q, areas);
        return found.isEmpty() && words.size() > 1 ? stored(String.join("", words), q, areas) : found; // "대관령 양떼목장" → 대관령양떼목장
    }

    private List<Spot> stored(String keyword, String q, List<Area> areas) {
        SearchCondition cond = new SearchCondition();
        cond.setKeyword(keyword);
        cond.setSidoCode(areas.size() == 1 ? areas.getFirst().sidoCode() : null);
        cond.setSort(SearchCondition.SORT_RELEVANCE);
        cond.setSize(10);
        List<Spot> same = new ArrayList<>();
        List<Spot> prefix = new ArrayList<>();
        for (Attraction a : attractions.search(cond).getItems()) {
            if (a.getLatitude() == null || a.getLongitude() == null || !inside(a.getAreaCode(), a.getGugunName(), areas)) {
                continue;
            }
            String title = a.getTitle().replaceAll("[\\[(].*?[\\])]", "").strip();
            String n = norm(title);
            Spot s = new Spot(title, a.getLatitude(), a.getLongitude(), a.getAreaCode(), shortSido(a.getSidoName()),
                    a.getGugunName(), a.getAddr1(), false, null);
            if (sameName(title, q, shortSido(a.getSidoName()), a.getGugunName())) { // "부산 감천문화마을"
                same.add(s);
            } else if (n.startsWith(q) && a.getContentTypeId() != null && SIGHT_TYPES.contains(a.getContentTypeId())) {
                prefix.add(s);
            }
        }
        return !same.isEmpty() ? same : prefix.stream().limit(1).toList();
    }

    /** km 안의 곳은 첫 번째만 남긴다 */
    private static List<Spot> apart(List<Spot> spots, double km) {
        List<Spot> out = new ArrayList<>();
        for (Spot s : spots) {
            if (out.stream().noneMatch(o -> o.km(s) <= km)) {
                out.add(s);
            }
        }
        return out;
    }

    private static Spot spot(LocalPlace p, List<Sido> sidos) {
        Integer sido = sidoCode(p, sidos);
        return new Spot(p.name(), p.lat(), p.lng(), sido, shortSido(sido == null ? p.region1() : sidoName(sido, sidos)),
                p.region2(), p.addr(), false, null);
    }

    /** radius(m) 안에서 가장 가까운 주차장. 없으면 null (관광지 좌표가 봉우리·초지 한가운데라 500m 안에 없을 때 쓴다) */
    NearPlace nearestParking(Spot s, int radius) {
        return kakao.categorySearch("PK6", s.lat(), s.lng(), radius, 1, props.kakaoKey()).stream().findFirst().orElse(null);
    }

    // ------------------------------------------------------------------ 이름 다듬기

    private static String overlap(String text) {
        return "'" + text + "' 이름을 쓰는 곳이 여러 곳이라 하나로 정하지 못했어요.";
    }

    /** 후보 이름 : "광주광역시", "경기 광주시" */
    private static String name(Area a, List<Sido> sidos) {
        String sido = shortSido(sidoName(a.sidoCode(), sidos));
        return a.gugun() != null ? sido + " " + a.gugun() : a.sidoCode() >= 2 && a.sidoCode() <= 7 ? sido + "광역시" : sido;
    }

    private static String sidoName(int code, List<Sido> sidos) {
        return sidos.stream().filter(s -> s.getSidoCode() == code).map(Sido::getSidoName).findFirst().orElse("");
    }

    /** "강원특별자치도" → "강원", "경상남도" → "경남" */
    static String shortSido(String name) {
        if (name == null || name.length() < 3) {
            return name;
        }
        return name.matches("(충청|전라|경상)[남북]도") ? "" + name.charAt(0) + name.charAt(2) : name.substring(0, 2);
    }

    /** 띄어쓰기·기호를 빼고 비교한다. "제주공항"과 "제주국제공항"은 같은 말 */
    static String norm(String s) {
        return s == null ? "" : s.replaceAll("[^가-힣a-zA-Z0-9]", "").toLowerCase(Locale.ROOT).replace("국제공항", "공항");
    }
}
