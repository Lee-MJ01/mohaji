package com.ssafy.bu0305.ai.tool;

import java.util.List;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.resource.dto.HotplaceInfo;
import com.ssafy.bu0305.model.dto.HotplaceSearch;
import com.ssafy.bu0305.model.service.HotplaceService;
import com.ssafy.bu0305.model.service.RegionService;

import lombok.RequiredArgsConstructor;

/** 핫플레이스 Tool : 회원이 올린 핫플을 지역별 좋아요 순으로 */
@Component
@RequiredArgsConstructor
public class HotplaceTool {

    static final int LIMIT = 5;

    private final HotplaceService hotplaceService;
    private final RegionService regionService;

    @Tool(name = "findHotplaces", description = "회원들이 올린 핫플레이스를 지역별 좋아요 순으로 최대 5곳 찾는다. 지역을 비우면 전국 인기 핫플이다.")
    public List<HotplaceInfo> findHotplaces(
            @ToolParam(description = "시도 이름. 예: 서울, 부산, 강원, 제주. 지역을 말하지 않았으면 비운다", required = false) String region,
            ToolContext ctx) {
        AiToolSupport.step(ctx, "핫플을 찾는 중이에요");
        return AiToolSupport.trace(ctx).record("findHotplaces", AiToolSupport.args("region", region),
                () -> {
                    RegionFinder.Area area = RegionFinder.find(region, regionService);
                    if (area == null && region != null && !region.isBlank()) {
                        return List.<HotplaceInfo>of(); // 모르는 지역에 전국 인기 핫플을 주지 않는다
                    }
                    HotplaceSearch cond = new HotplaceSearch();
                    cond.setSidoCode(area == null ? null : area.sidoCode());
                    cond.setSort("popular");
                    cond.setSize(LIMIT);
                    return hotplaceService.list(cond, null).getItems().stream().limit(LIMIT)
                            .map(HotplaceInfo::from).toList();
                },
                list -> list.size() + "곳",
                e -> List.of());
    }
}
