package com.ssafy.bu0305.ai.tool;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.resource.dto.AttractionInfo;
import com.ssafy.bu0305.ai.resource.dto.NearbyPlaces;
import com.ssafy.bu0305.ai.tool.RegionFinder.Area;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.Gugun;
import com.ssafy.bu0305.model.dto.SearchCondition;
import com.ssafy.bu0305.model.service.AttractionService;
import com.ssafy.bu0305.model.service.RegionService;

/** 관광지 Tool : 검색과 주변 장소. 로직은 기존 Service 에 위임한다 */
@Component
public class AttractionTool {

    static final int LIMIT = 5;

    private static final Pattern WORD_SPLIT = Pattern.compile("[^가-힣a-zA-Z0-9]+");
    /** 유형을 뜻하는 낱말 : 이름에서 찾지 않고 유형 조건으로 쓴다 */
    private static final Map<String, Integer> TYPE_WORDS = Map.of("맛집", 39, "식당", 39, "음식점", 39, "숙소", 32,
            "숙박", 32, "숙박시설", 32);
    /** 찾는 데 도움이 안 되는 낱말 */
    private static final Set<String> FILLER = Set.of("추천", "여행", "여행지", "관광", "관광지", "장소", "곳", "근처", "주변",
            "갈", "만한", "가볼", "좋은", "보이는", "있는", "할", "수", "인기", "유명한");
    private static final Map<String, List<String>> SYNONYMS = Map.of("카페", List.of("카페", "커피"));

    private final AttractionService attractionService;
    private final RegionService regionService;
    private final Clock clock;

    @Autowired
    public AttractionTool(AttractionService attractionService, RegionService regionService, Clock clock) {
        this.attractionService = attractionService;
        this.regionService = regionService;
        this.clock = clock;
    }

    public AttractionTool(AttractionService attractionService, RegionService regionService) {
        this(attractionService, regionService, Clock.system(ZoneId.of("Asia/Seoul")));
    }

    @Tool(name = "searchAttractions", description = "지역·유형·낱말로 '뭐하지' DB 의 장소(관광지·음식점·카페·숙소·체험 등)를 최대 5곳 찾는다. 낱말은 이름과 설명에서 찾는다. "
            + "note 가 있으면 요청한 조건과 다른 곳이다. 결과에 번호(no)와 위도·경도가 있어 날씨·충전소·주변 장소 조회의 입력으로 쓴다.")
    public List<AttractionInfo> searchAttractions(
            @ToolParam(description = "시도와 시군구. 예: 전남 여수시, 강원 강릉시, 부산 해운대구, 제주", required = false) String region,
            @ToolParam(description = "장소 이름이나 특징 낱말 1~3개를 띄어서. 지역 이름과 유형은 region, contentType 에 쓴다. 예: 경복궁, 한옥, 바다 카페", required = false) String keyword,
            @ToolParam(description = "유형: 관광지, 문화시설, 축제공연행사, 여행코스, 레포츠, 숙박, 쇼핑, 음식점", required = false) String contentType,
            ToolContext ctx) {
        AiToolSupport.step(ctx, "관광지를 찾는 중이에요");
        return AiToolSupport.trace(ctx).record("searchAttractions",
                AiToolSupport.args("region", region, "keyword", keyword, "contentType", contentType),
                () -> search(region, keyword, contentType),
                list -> list.size() + "곳" + titles(list),
                e -> List.of());
    }

    @Tool(name = "getNearbyPlaces", description = "관광지 번호(no) 기준 반경 5km 안의 다른 관광지와 회원 핫플레이스를 각각 최대 5곳 조회한다. 번호는 searchAttractions 결과에서 얻는다.")
    public NearbyPlaces getNearbyPlaces(
            @ToolParam(description = "기준 관광지 번호(no)") int attractionNo,
            ToolContext ctx) {
        AiToolSupport.step(ctx, "주변 장소를 살펴보는 중이에요");
        return AiToolSupport.trace(ctx).record("getNearbyPlaces", AiToolSupport.args("attractionNo", attractionNo),
                () -> new NearbyPlaces(
                        infos(attractionService.nearbyAttractions(attractionNo, LIMIT), null),
                        attractionService.nearbyHotplaces(attractionNo, LIMIT).stream()
                                .map(NearbyPlaces.HotplaceBrief::from).toList()),
                n -> "관광지 " + n.attractions().size() + "곳, 핫플 " + n.hotplaces().size() + "곳",
                e -> new NearbyPlaces(List.of(), List.of()));
    }

    private List<AttractionInfo> search(String region, String keyword, String contentType) {
        Area area = RegionFinder.find(region, regionService);
        Integer sidoCode = area == null ? null : area.sidoCode();
        Integer gugunCode = area == null ? null : area.gugunCode();
        Integer typeId = AiToolSupport.matchContentType(contentType);
        String kw = blankToNull(keyword);
        if (area == null && !isBlank(region)) {
            kw = kw == null ? region.trim() : region.trim() + " " + kw; // 시도·구군이 아닌 지역 표현은 낱말로 찾는다
        }
        List<String> words = new ArrayList<>(kw == null ? List.of() : List.of(WORD_SPLIT.split(kw)));
        for (String w : List.copyOf(words)) {
            Integer type = TYPE_WORDS.get(w);
            if (type != null && typeId == null) {
                typeId = type;
            }
            if (type != null || FILLER.contains(w) || w.isBlank()) {
                words.remove(w);
            }
        }
        if (words.isEmpty()) {
            kw = null; // "맛집 추천"처럼 유형·군말뿐이면 지역과 유형으로 찾는다
        }
        if (area == null && typeId == null && kw == null) {
            return infos(attractionService.getRecommendations(LIMIT), null);
        }

        // 1. 이름 검색 (낱말이 없으면 인기순)
        Map<Integer, Attraction> found = new LinkedHashMap<>();
        attractionService.search(condition(sidoCode, gugunCode, typeId, kw)).getItems().forEach(a -> found.put(a.getNo(), a));
        // 2. 모자라면 낱말을 나눠 이름과 설명에서. 낱말 속 지역 이름("여수 카페")은 지역 조건으로 바꾼다
        if (kw != null && found.size() < LIMIT) {
            Integer sido = sidoCode;
            Integer gugun = gugunCode;
            if (gugun == null) {
                List<Gugun> guguns = regionService.getAllGuguns();
                for (String w : List.copyOf(words)) {
                    Gugun g = RegionFinder.findGugun(w, sidoCode, guguns);
                    if (g != null && gugun == null) {
                        sido = g.getSidoCode();
                        gugun = g.getGugunCode();
                        words.remove(w);
                    }
                }
            }
            if (!words.isEmpty() || gugun != null) {
                List<String> terms = words.stream().flatMap(w -> SYNONYMS.getOrDefault(w, List.of(w)).stream()).distinct()
                        .toList();
                attractionService.searchByWords(sido, gugun, typeId, terms, LIMIT)
                        .forEach(a -> found.putIfAbsent(a.getNo(), a));
            }
            sidoCode = sido;
            gugunCode = gugun;
        }
        if (!found.isEmpty() || sidoCode == null) {
            return infos(found.values(), null);
        }
        // 3. 그래도 없으면 조건을 하나씩 풀고, 무엇이 다른지 note 로 알린다
        if (!words.isEmpty() && (gugunCode != null || typeId != null)) {
            List<Attraction> sameArea = attractionService.searchByWords(sidoCode, gugunCode, typeId, List.of(), LIMIT);
            if (!sameArea.isEmpty()) {
                return infos(sameArea, "'" + String.join(" ", words) + "'에 맞는 곳이 없어 같은 지역에서 대신 고른 곳");
            }
        }
        if (gugunCode != null) {
            return infos(attractionService.searchByWords(sidoCode, null, typeId, words, LIMIT),
                    "요청한 시군구에는 없어 같은 시도의 다른 지역에서 고른 곳");
        }
        return List.of();
    }

    private SearchCondition condition(Integer sidoCode, Integer gugunCode, Integer typeId, String keyword) {
        SearchCondition cond = new SearchCondition();
        cond.setSidoCode(sidoCode);
        cond.setGugunCode(gugunCode);
        cond.setContentTypeId(typeId);
        cond.setKeyword(keyword);
        cond.setSize(LIMIT);
        if (keyword == null) {
            // 키워드 없는 AI 검색은 가나다 앞부분만 나오지 않게 인기·그날 고정 씨앗으로 고른다
            cond.setSort(SearchCondition.SORT_AI);
            cond.setSeed(dailySeed(sidoCode, typeId));
        }
        return cond;
    }

    private List<AttractionInfo> infos(Collection<Attraction> found, String note) {
        List<Attraction> items = found.stream().limit(LIMIT).toList();
        attractionService.fillOverviews(items);
        return items.stream().map(a -> AttractionInfo.from(a, note)).toList();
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

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static String blankToNull(String s) {
        return isBlank(s) ? null : s.trim();
    }
}
