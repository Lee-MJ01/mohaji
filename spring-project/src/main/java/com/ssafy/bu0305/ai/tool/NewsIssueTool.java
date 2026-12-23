package com.ssafy.bu0305.ai.tool;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.resource.dto.NewsInfo;
import com.ssafy.bu0305.model.mapper.NewsMapper;
import com.ssafy.bu0305.model.service.RegionService;

import lombok.RequiredArgsConstructor;

/** 최근 이슈 Tool : 기간 안에 발행된 지역 뉴스를 최신순 최대 10건 */
@Component
@RequiredArgsConstructor
public class NewsIssueTool {

    static final int LIMIT = 10;
    static final int DEFAULT_DAYS = 14;

    private final NewsMapper newsMapper;
    private final RegionService regionService;
    private final Clock clock;

    @Tool(name = "findNewsIssues", description = "지역의 최근 뉴스(통제·행사·사고 등 여행에 영향을 줄 소식)를 기간으로 찾아 최신순 최대 10건 돌려준다. 기간을 비우면 최근 14일이다.")
    public List<NewsInfo> findNewsIssues(
            @ToolParam(description = "시도 이름. 예: 서울, 부산, 강원, 제주") String region,
            @ToolParam(description = "시작일 yyyy-MM-dd", required = false) String from,
            @ToolParam(description = "종료일 yyyy-MM-dd", required = false) String to,
            ToolContext ctx) {
        AiToolSupport.step(ctx, "최근 소식을 확인하는 중이에요");
        return AiToolSupport.trace(ctx).record("findNewsIssues",
                AiToolSupport.args("region", region, "from", from, "to", to),
                () -> {
                    RegionFinder.Area area = RegionFinder.find(region, regionService);
                    if (area == null) {
                        return List.<NewsInfo>of();
                    }
                    int sido = area.sidoCode();
                    LocalDate today = LocalDate.now(clock);
                    LocalDate start = parse(from, today.minusDays(DEFAULT_DAYS));
                    LocalDate end = parse(to, today);
                    return newsMapper.selectRecentBySido(sido, start.atStartOfDay(), LIMIT * 3).stream()
                            .filter(n -> n.getPublishedAt() == null || !n.getPublishedAt().toLocalDate().isAfter(end))
                            .limit(LIMIT).map(NewsInfo::from).toList();
                },
                list -> list.size() + "건",
                e -> List.of());
    }

    private static LocalDate parse(String text, LocalDate fallback) {
        if (text == null || text.isBlank()) {
            return fallback;
        }
        try {
            return LocalDate.parse(text.trim());
        } catch (DateTimeParseException e) {
            return fallback;
        }
    }
}
