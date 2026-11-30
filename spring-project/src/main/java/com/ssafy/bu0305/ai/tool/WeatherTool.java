package com.ssafy.bu0305.ai.tool;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.resource.dto.WeatherInfo;
import com.ssafy.bu0305.model.service.WeatherService;

import lombok.RequiredArgsConstructor;

/** 날씨 Tool : 좌표의 5일 예보 (외부 API 는 기존 WeatherService 가 호출) */
@Component
@RequiredArgsConstructor
public class WeatherTool {

    private final WeatherService weatherService;

    @Tool(name = "getWeatherForecast", description = "위도·경도 위치의 5일 날씨 예보(최저·최고 기온, 강수확률)를 조회한다. 좌표는 searchAttractions 결과의 lat, lng 를 쓴다.")
    public WeatherInfo getWeatherForecast(
            @ToolParam(description = "위도") double latitude,
            @ToolParam(description = "경도") double longitude,
            ToolContext ctx) {
        AiToolSupport.step(ctx, "날씨를 확인하는 중이에요");
        return AiToolSupport.trace(ctx).record("getWeatherForecast",
                AiToolSupport.args("latitude", latitude, "longitude", longitude),
                () -> WeatherInfo.from(weatherService.forecast(latitude, longitude)),
                w -> w.available() ? w.days().size() + "일 예보" : w.message(),
                e -> new WeatherInfo(false, "날씨를 가져오지 못했어요.", java.util.List.of()));
    }
}
