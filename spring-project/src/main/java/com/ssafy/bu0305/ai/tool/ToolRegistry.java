package com.ssafy.bu0305.ai.tool;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.exception.ApiException;

/** Tool 키 → Tool 객체. single 모드의 선택지와 /api/ai/tools 목록의 근거 */
@Component
public class ToolRegistry {

    private final Map<String, Object> tools = new LinkedHashMap<>();

    public ToolRegistry(MemberTool member, AttractionTool attraction, WeatherTool weather, EvChargerTool charger,
            NewsTool news, ItineraryTool itinerary, HotplaceTool hotplace, ReviewTool review,
            NewsIssueTool newsIssue, RouteTool route, ParkingTool parking) {
        tools.put("member", member);
        tools.put("attraction", attraction);
        tools.put("weather", weather);
        tools.put("charger", charger);
        tools.put("news", news);
        tools.put("itinerary", itinerary);
        tools.put("hotplace", hotplace);
        tools.put("review", review);
        tools.put("newsIssue", newsIssue);
        tools.put("route", route);
        tools.put("parking", parking);
    }

    /** 모르는 키 → 400 */
    public Object get(String key) {
        Object tool = key == null ? null : tools.get(key);
        if (tool == null) {
            throw ApiException.badRequest("알 수 없는 도구예요.");
        }
        return tool;
    }

    public List<Object> all() {
        return new ArrayList<>(tools.values());
    }

    /** 키별 Tool 이름·설명 (클래스에 메서드가 2개면 2줄) */
    public List<ToolInfo> describe() {
        List<ToolInfo> infos = new ArrayList<>();
        tools.forEach((key, tool) -> {
            for (ToolCallback cb : ToolCallbacks.from(tool)) {
                infos.add(new ToolInfo(key, cb.getToolDefinition().name(), cb.getToolDefinition().description()));
            }
        });
        return infos;
    }

    public record ToolInfo(String key, String name, String description) {
    }
}
