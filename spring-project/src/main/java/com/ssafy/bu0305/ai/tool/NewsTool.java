package com.ssafy.bu0305.ai.tool;

import java.util.List;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.resource.dto.NewsInfo;
import com.ssafy.bu0305.model.dto.NewsSearch;
import com.ssafy.bu0305.model.service.NewsService;
import com.ssafy.bu0305.model.service.RegionService;

import lombok.RequiredArgsConstructor;

/** 여행 뉴스 Tool : 수집된 뉴스를 지역·키워드로 최대 5건 */
@Component
@RequiredArgsConstructor
public class NewsTool {

    static final int LIMIT = 5;

    private final NewsService newsService;
    private final RegionService regionService;

    @Tool(name = "searchTravelNews", description = "수집된 여행·관광 뉴스를 지역과 제목 키워드로 최대 5건 찾는다. 뉴스 제목·출처·링크를 돌려준다. 어떤 축제가 있는지는 searchAttractions 로 찾고, 이 도구는 소식을 더할 때만 쓴다.")
    public List<NewsInfo> searchTravelNews(
            @ToolParam(description = "시도 이름. 예: 서울, 부산, 강원, 제주. 지역을 말하지 않았으면 비운다", required = false) String region,
            @ToolParam(description = "제목 키워드 하나. 예: 여수, 축제, 불꽃", required = false) String keyword,
            ToolContext ctx) {
        AiToolSupport.step(ctx, "여행 소식을 찾는 중이에요");
        return AiToolSupport.trace(ctx).record("searchTravelNews",
                AiToolSupport.args("region", region, "keyword", keyword),
                () -> {
                    NewsSearch cond = new NewsSearch();
                    RegionFinder.Area area = RegionFinder.find(region, regionService);
                    cond.setSidoCode(area == null ? null : area.sidoCode());
                    cond.setKeyword(keyword == null || keyword.isBlank() ? null : keyword.trim());
                    cond.setSize(LIMIT);
                    return newsService.list(cond).getItems().stream().limit(LIMIT).map(NewsInfo::from).toList();
                },
                list -> list.size() + "건",
                e -> List.of());
    }
}
