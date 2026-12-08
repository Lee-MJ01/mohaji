package com.ssafy.bu0305.ai.tool;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.resource.dto.AttractionInfo;
import com.ssafy.bu0305.ai.resource.dto.NearbyPlaces;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.SearchCondition;
import com.ssafy.bu0305.model.service.AttractionService;
import com.ssafy.bu0305.model.service.RegionService;

/** 관광지 Tool : 검색과 주변 장소. 로직은 기존 Service 에 위임한다 */
@Component
public class AttractionTool {

    static final int LIMIT = 5;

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

    @Tool(name = "searchAttractions", description = "지역·키워드·유형으로 EnjoyTrip DB 의 관광지를 최대 5곳 찾는다. 결과에 번호(no)와 위도·경도가 있어 날씨·충전소·주변 장소 조회의 입력으로 쓴다.")
    public List<AttractionInfo> searchAttractions(
            @ToolParam(description = "시도 이름. 예: 서울, 부산, 강원, 제주", required = false) String region,
            @ToolParam(description = "관광지 이름 키워드. 예: 해운대, 경복궁", required = false) String keyword,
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
                        attractionService.nearbyAttractions(attractionNo, LIMIT).stream().map(AttractionInfo::from)
                                .toList(),
                        attractionService.nearbyHotplaces(attractionNo, LIMIT).stream()
                                .map(NearbyPlaces.HotplaceBrief::from).toList()),
                n -> "관광지 " + n.attractions().size() + "곳, 핫플 " + n.hotplaces().size() + "곳",
                e -> new NearbyPlaces(List.of(), List.of()));
    }

    private List<AttractionInfo> search(String region, String keyword, String contentType) {
        Integer sidoCode = AiToolSupport.matchSidoCode(region, regionService.getSidos());
        Integer typeId = AiToolSupport.matchContentType(contentType);
        String kw = blankToNull(keyword);
        if (sidoCode == null && !isBlank(region) && kw == null) {
            kw = region.trim(); // 시도 이름이 아닌 지역 표현은 이름 키워드로 찾는다
        }
        if (sidoCode == null && typeId == null && kw == null) {
            return attractionService.getRecommendations(LIMIT).stream().map(AttractionInfo::from).toList();
        }
        SearchCondition cond = new SearchCondition();
        cond.setSidoCode(sidoCode);
        cond.setContentTypeId(typeId);
        cond.setKeyword(kw);
        cond.setSize(LIMIT);
        if (kw == null) {
            // 키워드 없는 AI 검색은 가나다 앞부분만 나오지 않게 인기·그날 고정 씨앗으로 고른다
            cond.setSort(SearchCondition.SORT_AI);
            cond.setSeed(dailySeed(sidoCode, typeId));
        }
        List<Attraction> items = attractionService.search(cond).getItems();
        return items.stream().limit(LIMIT).map(AttractionInfo::from).toList();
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
