package com.ssafy.bu0305.ai.tool;

import java.util.List;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.resource.dto.ChargerSummary;
import com.ssafy.bu0305.model.service.EvChargerService;

import lombok.RequiredArgsConstructor;

/** 전기차 충전소 Tool : 좌표 반경 3km */
@Component
@RequiredArgsConstructor
public class EvChargerTool {

    static final double RADIUS_KM = 3.0;

    private final EvChargerService evChargerService;

    @Tool(name = "findEvChargers", description = "위도·경도 반경 3km 안의 전기차 충전소와 충전 가능 여부를 조회한다. 좌표는 searchAttractions 결과의 lat, lng 를 쓴다.")
    public ChargerSummary findEvChargers(
            @ToolParam(description = "위도") double latitude,
            @ToolParam(description = "경도") double longitude,
            ToolContext ctx) {
        AiToolSupport.step(ctx, "충전소를 찾는 중이에요");
        return AiToolSupport.trace(ctx).record("findEvChargers",
                AiToolSupport.args("latitude", latitude, "longitude", longitude),
                () -> ChargerSummary.from(evChargerService.stations(latitude, longitude, RADIUS_KM)),
                c -> c.stationCount() + "곳 (사용 가능 " + c.availableStations() + "곳)",
                e -> new ChargerSummary(0, 0, List.of()));
    }
}
