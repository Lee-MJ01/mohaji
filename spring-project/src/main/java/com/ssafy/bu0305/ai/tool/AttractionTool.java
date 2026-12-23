package com.ssafy.bu0305.ai.tool;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.resource.dto.AttractionInfo;
import com.ssafy.bu0305.ai.resource.dto.NearbyPlaces;
import com.ssafy.bu0305.ai.resource.dto.PlaceCheck;
import com.ssafy.bu0305.ai.tool.PlaceWords.Word;
import com.ssafy.bu0305.ai.tool.RegionFinder.Found;
import com.ssafy.bu0305.external.TourOverviewClient;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.PlaceSearch;
import com.ssafy.bu0305.model.dto.RegionKey;
import com.ssafy.bu0305.model.dto.SearchCondition;
import com.ssafy.bu0305.model.service.AttractionService;
import com.ssafy.bu0305.model.service.RegionService;

/** 관광지 Tool : 검색, 이름 확인, 주변 장소 */
@Component
public class AttractionTool {

    static final int LIMIT = 5;
    /** 전국·여러 지역·대표 장소처럼 고를 폭이 필요한 검색과 이름 확인 */
    static final int WIDE_LIMIT = 8;
    /** 분위기·종류로 찾은 곳이 이보다 적으면 조건을 푼 곳도 이어 붙인다 */
    private static final int FEW = 3;
    /** 검색 결과에서 설명을 받아 오는 곳 수 (관광공사 하루 호출 한도) */
    private static final int OVERVIEW_TOP = 3;
    private static final int FESTIVAL = 15;
    private static final List<Integer> SHOPS = List.of(32, 38, 39);

    private final AttractionService attractionService;
    private final RegionService regionService;
    private final TourOverviewClient overviewClient;
    private final Clock clock;

    @Autowired
    public AttractionTool(AttractionService attractionService, RegionService regionService,
            TourOverviewClient overviewClient, Clock clock) {
        this.attractionService = attractionService;
        this.regionService = regionService;
        this.overviewClient = overviewClient;
        this.clock = clock;
    }

    public AttractionTool(AttractionService attractionService, RegionService regionService, Clock clock) {
        this(attractionService, regionService, null, clock);
    }

    public AttractionTool(AttractionService attractionService, RegionService regionService) {
        this(attractionService, regionService, Clock.system(ZoneId.of("Asia/Seoul")));
    }

    @Tool(name = "searchAttractions", description = "'뭐하지' 자료에서 관광지·맛집·카페·술집·숙소·캠핑장·체험·축제를 지역, 낱말, 유형으로 찾는다. 축제와 행사도 이 도구로 찾는다. "
            + "note 는 요청과 다른 점이나 확인할 점이니 답에서 밝힌다. 결과의 번호(no)와 위도·경도는 날씨·충전소·주변 장소 조회에 쓴다.")
    public List<AttractionInfo> searchAttractions(
            @ToolParam(description = "사용자가 말했거나 대화에서 정해진 지역. 시군구나 동네까지 쓴다. 예: 전남 여수시, 제주 애월, 경주 황리단길, 서울 성수동. "
                    + "지역을 말하지 않았으면 짐작하지 말고 비운다. 시도를 말하지 않은 고성·중구처럼 여러 곳에 있는 이름은 시도를 붙이지 말고 그대로 쓴다.", required = false) String region,
            @ToolParam(description = "찾는 것을 나타내는 낱말 1~3개를 띄어서. 지역은 쓰지 않는다. 예: 글램핑, 술집, 바다 카페, 강아지, 놀거리, 해돋이. 지역의 볼거리 전체면 비운다.", required = false) String keyword,
            @ToolParam(description = "유형이 분명할 때만: 관광지, 문화시설, 축제공연행사, 여행코스, 레포츠, 숙박, 쇼핑, 음식점. 카페·술집은 음식점, 글램핑·캠핑장은 레포츠다. 애매하면 비운다.", required = false) String contentType,
            ToolContext ctx) {
        AiToolSupport.step(ctx, "관광지를 찾는 중이에요");
        return AiToolSupport.trace(ctx).record("searchAttractions",
                AiToolSupport.args("region", region, "keyword", keyword, "contentType", contentType),
                () -> search(region, keyword, contentType),
                list -> list.size() + "곳" + titles(list),
                e -> List.of());
    }

    @Tool(name = "checkPlaces", description = "이름을 아는 장소가 '뭐하지' 자료에 있는지 한 번에 확인하고 설명을 받는다. 두 경우에 쓴다. "
            + "(1) 사용자가 장소 이름을 말하며 어떤 곳인지 물을 때. "
            + "(2) 야경, 해돋이, 겨울바다, 비 오는 날 실내, 사진 명소, 그 도시의 대표 명소처럼 이름만으로는 검색되지 않는 조건일 때: 네가 아는 조건에 맞는 유명한 장소 이름을 5~8개 넣는다. "
            + "found 에 있는 곳만 소개하고 notFound 는 자료에 없는 이름이니 추천하지 않는다.")
    public PlaceCheck checkPlaces(
            @ToolParam(description = "장소 이름 1~8개. 줄이지 않은 정식 이름으로 쓴다. 예: 순천만습지, 전주한옥마을, 오동도") List<String> names,
            @ToolParam(description = "그 장소들이 있는 시도와 시군구. 예: 전남 순천시, 부산. 이름이 같은 다른 지역의 장소를 거르니 알면 꼭 쓴다. 여러 시도의 장소를 함께 확인할 때는 비운다.", required = false) String region,
            ToolContext ctx) {
        AiToolSupport.step(ctx, "장소를 확인하는 중이에요");
        return AiToolSupport.trace(ctx).record("checkPlaces", AiToolSupport.args("names", names, "region", region),
                () -> check(names, region),
                r -> r.found().size() + "곳" + titles(r.found()) + (r.notFound().isEmpty() ? "" : ", 없는 이름 " + r.notFound().size() + "개"),
                e -> new PlaceCheck(List.of(), List.of()));
    }

    @Tool(name = "getNearbyPlaces", description = "관광지 번호(no) 기준 반경 5km 안의 다른 관광지와 회원 핫플레이스를 각각 최대 5곳 조회한다. 번호는 searchAttractions 결과에서 얻는다.")
    public NearbyPlaces getNearbyPlaces(
            @ToolParam(description = "기준 관광지 번호(no)") int attractionNo,
            ToolContext ctx) {
        AiToolSupport.step(ctx, "주변 장소를 살펴보는 중이에요");
        return AiToolSupport.trace(ctx).record("getNearbyPlaces", AiToolSupport.args("attractionNo", attractionNo),
                () -> new NearbyPlaces(
                        nearbyInfos(attractionNo),
                        attractionService.nearbyHotplaces(attractionNo, LIMIT).stream()
                                .map(NearbyPlaces.HotplaceBrief::from).toList()),
                n -> "관광지 " + n.attractions().size() + "곳, 핫플 " + n.hotplaces().size() + "곳",
                e -> new NearbyPlaces(List.of(), List.of()));
    }

    private List<AttractionInfo> nearbyInfos(int attractionNo) {
        List<Attraction> items = attractionService.nearbyAttractions(attractionNo, LIMIT);
        attractionService.fillOverviews(items);
        return items.stream().map(a -> info(a)).toList();
    }

    private List<AttractionInfo> search(String region, String keyword, String contentType) {
        Found where = RegionFinder.parse(region, keyword, regionService);
        PlaceWords said = PlaceWords.of(where.rest(), AiToolSupport.matchContentType(contentType));
        List<RegionKey> areas = where.areas();
        String sameName = areas.size() < 2 ? null
                : "이름이 같은 지역이 여러 곳이라 확인 필요(" + String.join(", ", where.names()) + ")";
        if (said.words().isEmpty()) {
            return popular(areas, said, sameName);
        }

        List<Attraction> found = findByWords(areas, said, said.words());
        // 구군을 모르는 동네의 카페("성수동 카페")가 적으면, 그 동네가 있는 구군을 자료에서 알아내 다시 찾는다
        if (said.kind() && said.phrase() != null && (areas.isEmpty() || areas.size() == 1 && areas.getFirst().gugunCode() == null)
                && found.stream().filter(a -> Fit.of(a, said, List.of()).missing().isEmpty()).count() < FEW) {
            RegionKey home = homeOf(findByWords(areas, said, said.words().stream().filter(Word::isName).toList()));
            if (home != null) {
                areas = List.of(home);
                found = findByWords(areas, said, said.words());
            }
        }
        if (found.isEmpty()) {
            return areas.isEmpty() ? List.of() : withoutWords(areas, said, sameName);
        }
        return pick(found, areas, said, sameName);
    }

    private List<Attraction> findByWords(List<RegionKey> areas, PlaceWords said, List<Word> words) {
        PlaceSearch cond = condition(areas, said);
        cond.setWide(areas.size() == 1);
        cond.setWords(words.stream().map(Word::terms).toList());
        if (words.equals(said.words())) {
            cond.setKindFirst(said.kind());
            cond.setPhrase(said.phrase());
        } else {
            cond.setOnlyTypes(false);
        }
        // 분위기·종류로 넓게 찾을 때는 한 지역에 몰리지 않게 나눠 고른다
        if (words.stream().noneMatch(Word::isName) && (areas.isEmpty() || areas.getFirst().gugunCode() == null)) {
            cond.setByGugun(!areas.isEmpty());
            cond.setPerArea(areas.isEmpty() ? 2 : FEW);
        }
        return attractionService.searchPlaces(cond);
    }

    /** 찾은 곳이 가장 많이 모인 시군구. 없으면 null */
    private static RegionKey homeOf(List<Attraction> found) {
        return found.stream().filter(a -> a.getAreaCode() != null && a.getSiGunGuCode() != null)
                .collect(Collectors.groupingBy(a -> new RegionKey(a.getAreaCode(), a.getSiGunGuCode()), LinkedHashMap::new,
                        Collectors.counting()))
                .entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
    }

    /** 조건이 가장 덜 풀린 곳만 고른다. 분위기·종류로 찾아 몇 곳 없으면 낱말이 맞는 다른 유형·구군도 이어 붙인다 */
    private List<AttractionInfo> pick(List<Attraction> found, List<RegionKey> areas, PlaceWords said, String sameName) {
        Fit best = Fit.of(found.getFirst(), said, areas);
        List<Attraction> picked = found.stream().filter(a -> Fit.of(a, said, areas).sameLevel(best)).toList();
        if (picked.size() < FEW && best.missing().isEmpty()) {
            picked = found.stream().filter(a -> {
                Fit f = Fit.of(a, said, areas);
                return f.sameLevel(best) || said.onlyKnown() && f.missing().isEmpty()
                        || said.kind() && !f.otherKind() && !f.otherGugun();
            }).toList();
        }
        picked = picked.stream().limit(areas.size() == 1 ? LIMIT : WIDE_LIMIT).toList();
        if (said.phrase() != null) {
            addOverviews(picked.subList(0, Math.min(OVERVIEW_TOP, picked.size())));
        }
        return picked.stream().map(a -> info(a, Fit.of(a, said, areas).note(said.asked()), sameName)).toList();
    }

    /** 낱말 없이 지역·유형만 말했을 때 : 유형을 말하지 않았으면 볼거리부터 */
    private List<AttractionInfo> popular(List<RegionKey> areas, PlaceWords said, String sameName) {
        Integer typeId = said.types().isEmpty() ? null : said.types().getFirst();
        if (areas.isEmpty() && typeId == null) {
            List<Attraction> items = attractionService.getRecommendations(LIMIT);
            attractionService.fillOverviews(items);
            return items.stream().map(a -> info(a)).toList();
        }
        if (areas.size() > 1) {
            return withoutShops(attractionService.searchPlaces(condition(areas, said)), typeId).stream().limit(WIDE_LIMIT)
                    .map(a -> info(a, sameName)).toList();
        }
        RegionKey area = areas.isEmpty() ? new RegionKey(0, null) : areas.getFirst();
        SearchCondition cond = new SearchCondition();
        cond.setSidoCode(areas.isEmpty() ? null : area.sidoCode());
        cond.setGugunCode(area.gugunCode());
        cond.setContentTypeId(typeId);
        cond.setSize(typeId == null || typeId == FESTIVAL ? WIDE_LIMIT : LIMIT);
        // 가나다 앞부분만 나오지 않게 인기·그날 고정 씨앗으로 고른다
        cond.setSort(SearchCondition.SORT_AI);
        cond.setSeed(dailySeed(cond.getSidoCode(), typeId));
        List<Attraction> found = attractionService.search(cond).getItems();
        if (found.isEmpty() && area.gugunCode() != null) {
            return attractionService.searchPlaces(condition(List.of(new RegionKey(area.sidoCode(), null)), said)).stream()
                    .limit(LIMIT).map(a -> info(a, Fit.OTHER_GUGUN)).toList();
        }
        return withoutShops(found, typeId).stream().limit(cond.getSize()).map(a -> info(a)).toList();
    }

    private static boolean isShop(Attraction a) {
        return a.getContentTypeId() != null && SHOPS.contains(a.getContentTypeId());
    }

    /** 유형을 말하지 않은 볼거리에는 식당·숙소·상점을 섞지 않는다 (그것뿐이면 그대로 둔다) */
    private static List<Attraction> withoutShops(List<Attraction> found, Integer typeId) {
        List<Attraction> sights = found.stream().filter(a -> !isShop(a)).toList();
        return typeId != null || sights.isEmpty() ? found : sights;
    }

    /** 낱말에 맞는 곳이 하나도 없을 때 : 같은 지역에서 대신 고른다 */
    private List<AttractionInfo> withoutWords(List<RegionKey> areas, PlaceWords said, String sameName) {
        String words = String.join(" ", said.words().stream().map(Word::text).toList());
        return attractionService.searchPlaces(condition(areas, said)).stream().limit(LIMIT)
                .map(a -> info(a, "'" + words + "'에 맞는 곳이 없어 같은 지역에서 대신 고른 곳", sameName)).toList();
    }

    private static PlaceSearch condition(List<RegionKey> areas, PlaceWords said) {
        PlaceSearch cond = new PlaceSearch();
        cond.setAreas(areas);
        cond.setTypes(said.types().isEmpty() && said.words().isEmpty() ? List.of(12) : said.types());
        cond.setTypeAsked(said.asked());
        // 낱말을 지킨 채 유형을 먼저 푼다 : 종류 낱말(카페)이 있거나 낱말이 없을 때만 유형으로 거른다
        cond.setOnlyTypes(said.asked() && (said.kind() || said.words().isEmpty()));
        return cond;
    }

    /** 요청한 조건 중 맞지 않는 것. otherKind 는 찾는 것의 종류(카페)부터 다른 곳 */
    private record Fit(List<String> missing, boolean otherKind, boolean otherType, boolean otherGugun) {

        static final String OTHER_GUGUN = "요청한 시군구에는 없어 같은 시도의 다른 지역에서 고른 곳";

        static Fit of(Attraction a, PlaceWords said, List<RegionKey> areas) {
            List<String> missing = said.words().size() == 1 ? List.of()
                    : said.words().stream().filter(w -> !hit(a, w)).map(Word::text).toList();
            boolean otherType = said.asked() ? a.getContentTypeId() == null || !said.types().contains(a.getContentTypeId())
                    : said.onlyKnown() && !said.types().isEmpty() && isShop(a);
            Integer gugun = areas.size() == 1 ? areas.getFirst().gugunCode() : null;
            boolean otherKind = said.kind() && missing.contains(said.words().getFirst().text());
            return new Fit(missing, otherKind, otherType, gugun != null && !gugun.equals(a.getSiGunGuCode()));
        }

        boolean sameLevel(Fit o) {
            return missing.size() == o.missing.size() && otherKind == o.otherKind && otherType == o.otherType
                    && otherGugun == o.otherGugun;
        }

        private static boolean hit(Attraction a, Word word) {
            String text = String.join(" ", Objects.toString(a.getTitle(), ""),
                    word.isName() ? a.getTitle().replace(" ", "") + " " + Objects.toString(a.getAddr1(), "") : "",
                    Objects.toString(a.getOverview(), "")).toLowerCase(Locale.ROOT);
            return word.terms().stream().anyMatch(t -> text.contains(t.toLowerCase(Locale.ROOT)));
        }

        String note(boolean asked) {
            List<String> notes = new ArrayList<>();
            if (!missing.isEmpty()) {
                notes.add("'" + String.join(" ", missing) + "' 여부는 자료로 확인되지 않은 곳");
            }
            if (otherType && asked) {
                notes.add("유형이 요청과 다른 곳");
            }
            if (otherGugun) {
                notes.add(OTHER_GUGUN);
            }
            return notes.isEmpty() ? null : String.join(". ", notes);
        }
    }

    /** 말한 이름마다 가장 잘 맞는 곳 하나. 지역 → 이름이 같은 정도 → 유형(관광지 먼저) 순으로 고른다 */
    private PlaceCheck check(List<String> names, String region) {
        List<PlaceName> asked = (names == null ? List.<String>of() : names).stream()
                .filter(n -> n != null && !n.isBlank()).map(n -> PlaceName.of(n, regionService))
                .filter(n -> n.full().length() >= 2).distinct().limit(WIDE_LIMIT).toList();
        List<RegionKey> areas = RegionFinder.parse(region, null, regionService).areas();
        List<Attraction> rows = attractionService.findByNames(areas.stream().map(RegionKey::sidoCode).distinct().toList(),
                asked.stream().flatMap(n -> n.searchTerms().stream()).distinct().toList());

        Map<Integer, Attraction> found = new LinkedHashMap<>();
        Map<Integer, String> notes = new HashMap<>();
        List<String> notFound = new ArrayList<>();
        for (PlaceName name : asked) {
            List<RegionKey> near = areas.isEmpty() ? name.areas() : areas;
            // 말한 시군구 밖이면 이름이 같은 곳만 받는다. 지역을 모르면 다른 동네 식당보다 관광지를 먼저 본다
            List<Attraction> same = rows.stream()
                    .filter(a -> inside(a, near) ? name.score(a) > 0 : name.same(a))
                    .sorted(Comparator.comparing((Attraction a) -> !inside(a, near))
                            .thenComparing(a -> near.isEmpty() && !PlaceName.isSight(a))
                            .thenComparing(a -> -name.score(a))
                            .thenComparing(a -> a.getContentId() == null ? Integer.MAX_VALUE : a.getContentId()))
                    .toList();
            if (same.isEmpty()) {
                notFound.add(name.text());
                continue;
            }
            Attraction best = same.getFirst();
            if (found.putIfAbsent(best.getNo(), best) == null) {
                notes.put(best.getNo(), checkNote(name, best, same, near));
            }
        }
        addOverviews(found.values());
        return new PlaceCheck(found.values().stream().map(a -> info(a, notes.get(a.getNo()))).toList(), notFound);
    }

    private static String checkNote(PlaceName name, Attraction best, List<Attraction> same, List<RegionKey> near) {
        if (!inside(best, near)) {
            return "요청한 시군구가 아니라 " + best.getGugunName() + "에 있는 곳";
        }
        if (!name.same(best)) {
            return "'" + name.text() + "'이(가) 들어간 이름으로 자료에 있는 곳";
        }
        String others = same.stream().filter(a -> near.isEmpty() && PlaceName.isSight(a) && name.same(a)
                && !Objects.equals(a.getAreaCode(), best.getAreaCode()))
                .map(a -> a.getSidoName() + " " + a.getGugunName()).distinct().limit(3).collect(Collectors.joining(", "));
        return others.isEmpty() ? null : "이름이 같은 곳이 " + others + "에도 있음";
    }

    private static boolean inside(Attraction a, List<RegionKey> areas) {
        return areas.isEmpty() || areas.stream().anyMatch(r -> Objects.equals(r.sidoCode(), a.getAreaCode())
                && (r.gugunCode() == null || r.gugunCode().equals(a.getSiGunGuCode())));
    }

    /** 우리 자료에 설명이 없는 곳은 관광공사에서 받아 채운다 (못 받으면 그대로 둔다) */
    private void addOverviews(Collection<Attraction> items) {
        List<Attraction> empty = items.stream()
                .filter(a -> a.getContentId() != null && (a.getOverview() == null || a.getOverview().isBlank())).toList();
        if (overviewClient == null || empty.isEmpty()) {
            return;
        }
        Map<Integer, String> found = overviewClient.fetchAll(empty.stream().map(Attraction::getContentId).toList());
        empty.forEach(a -> a.setOverview(found.get(a.getContentId())));
    }

    private static AttractionInfo info(Attraction a, String... notes) {
        List<String> all = new ArrayList<>(Arrays.stream(notes).filter(Objects::nonNull).toList());
        if (Objects.equals(a.getContentTypeId(), FESTIVAL)) {
            all.add("개최 날짜는 자료에 없어 확인 필요");
        }
        return AttractionInfo.from(a, all.isEmpty() ? null : String.join(". ", all));
    }

    int dailySeed(Integer sidoCode, Integer typeId) {
        int hash = Objects.hash(LocalDate.now(clock), sidoCode, typeId);
        return hash == Integer.MIN_VALUE ? 1 : Math.abs(hash) + 1;
    }

    private static String titles(List<AttractionInfo> list) {
        if (list.isEmpty()) {
            return "";
        }
        return " : " + list.stream().limit(3).map(AttractionInfo::title).collect(Collectors.joining(", "));
    }
}
