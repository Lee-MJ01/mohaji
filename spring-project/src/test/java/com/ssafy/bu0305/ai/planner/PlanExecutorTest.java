package com.ssafy.bu0305.ai.planner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.model.ToolContext;

import com.ssafy.bu0305.ai.resource.dto.AttractionInfo;
import com.ssafy.bu0305.ai.resource.dto.MemberProfile;
import com.ssafy.bu0305.ai.resource.dto.WeatherInfo;
import com.ssafy.bu0305.ai.tool.AttractionTool;
import com.ssafy.bu0305.ai.tool.EvChargerTool;
import com.ssafy.bu0305.ai.tool.MemberTool;
import com.ssafy.bu0305.ai.tool.NewsTool;
import com.ssafy.bu0305.ai.tool.WeatherTool;

/** F1204 핵심 증거 : 앞 Tool 의 결과(좌표·시도 이름)가 다음 Tool 의 입력으로 전달된다 */
class PlanExecutorTest {

    MemberTool memberTool = mock(MemberTool.class);
    AttractionTool attractionTool = mock(AttractionTool.class);
    WeatherTool weatherTool = mock(WeatherTool.class);
    EvChargerTool evChargerTool = mock(EvChargerTool.class);
    NewsTool newsTool = mock(NewsTool.class);
    PlanExecutor executor;

    @BeforeEach
    void setUp() {
        executor = new PlanExecutor(memberTool, attractionTool, weatherTool, evChargerTool, newsTool);
    }

    private static ExecutionPlan plan(ToolName... tools) {
        return new ExecutionPlan(java.util.Arrays.stream(tools).map(t -> new PlanStep(t, "test")).toList(),
                List.of());
    }

    private static AttractionInfo place(int no, Double lat, Double lng) {
        return new AttractionInfo(no, "해운대해수욕장", "관광지", "부산", "해운대구", "주소", lat, lng, "개요");
    }

    @Test
    void 검색_결과의_좌표가_날씨와_충전소_호출_인자로_전달된다() {
        TravelIntent intent = new TravelIntent("부산", "해운대", null, false, true, true, true, true, false, false);
        ExecutionContext ctx = ExecutionContext.start(intent, null);
        when(attractionTool.searchAttractions(eq("부산"), eq("해운대"), isNull(), any(ToolContext.class)))
                .thenReturn(List.of(place(77, 35.158, 129.160)));
        when(weatherTool.getWeatherForecast(anyDouble(), anyDouble(), any())).thenReturn(new WeatherInfo(true, null, List.of()));

        executor.execute(plan(ToolName.SEARCH_ATTRACTIONS, ToolName.NEARBY_PLACES, ToolName.WEATHER, ToolName.EV_CHARGERS),
                ctx);

        ArgumentCaptor<Double> lat = ArgumentCaptor.forClass(Double.class);
        ArgumentCaptor<Double> lng = ArgumentCaptor.forClass(Double.class);
        verify(weatherTool).getWeatherForecast(lat.capture(), lng.capture(), any());
        assertThat(lat.getValue()).isEqualTo(35.158);
        assertThat(lng.getValue()).isEqualTo(129.160);
        verify(evChargerTool).findEvChargers(eq(35.158), eq(129.160), any());
        verify(attractionTool).getNearbyPlaces(eq(77), any());
        assertThat(ctx.skipped()).isEmpty();
    }

    @Test
    void 검색_결과가_0건이면_날씨_충전소_주변은_호출하지_않는다() {
        TravelIntent intent = new TravelIntent("부산", "없는곳", null, false, true, true, true, true, false, false);
        ExecutionContext ctx = ExecutionContext.start(intent, null);
        when(attractionTool.searchAttractions(any(), any(), any(), any())).thenReturn(List.of());

        executor.execute(plan(ToolName.SEARCH_ATTRACTIONS, ToolName.NEARBY_PLACES, ToolName.WEATHER, ToolName.EV_CHARGERS),
                ctx);

        verify(weatherTool, never()).getWeatherForecast(anyDouble(), anyDouble(), any());
        verify(evChargerTool, never()).findEvChargers(anyDouble(), anyDouble(), any());
        verify(attractionTool, never()).getNearbyPlaces(anyInt(), any());
        assertThat(ctx.skipped()).hasSize(3).allMatch(s -> s.contains("앞 단계 결과"));
    }

    @Test
    void 좌표가_없는_장소면_날씨는_건너뛰고_주변은_호출한다() {
        TravelIntent intent = new TravelIntent("부산", null, null, false, true, true, false, true, false, false);
        ExecutionContext ctx = ExecutionContext.start(intent, null);
        when(attractionTool.searchAttractions(any(), any(), any(), any())).thenReturn(List.of(place(5, null, null)));

        executor.execute(plan(ToolName.SEARCH_ATTRACTIONS, ToolName.NEARBY_PLACES, ToolName.WEATHER), ctx);

        verify(weatherTool, never()).getWeatherForecast(anyDouble(), anyDouble(), any());
        verify(attractionTool).getNearbyPlaces(eq(5), any());
        assertThat(ctx.skipped()).hasSize(1);
    }

    @Test
    void 프로필의_시도_이름이_검색_지역_인자가_된다() {
        TravelIntent intent = new TravelIntent(null, null, null, true, true, false, false, false, false, false);
        ExecutionContext ctx = ExecutionContext.start(intent, "ssafy");
        when(memberTool.getMyProfile(any())).thenReturn(new MemberProfile("김싸피", "강원특별자치도", null, 32));
        when(attractionTool.searchAttractions(any(), any(), any(), any())).thenReturn(List.of(place(1, 37.0, 128.0)));

        executor.execute(plan(ToolName.MY_PROFILE, ToolName.SEARCH_ATTRACTIONS), ctx);

        verify(attractionTool).searchAttractions(eq("강원특별자치도"), isNull(), isNull(), any());
        assertThat(ctx.region()).isEqualTo("강원특별자치도");
    }

    @Test
    void 관심_지역이_없으면_검색을_건너뛴다() {
        TravelIntent intent = new TravelIntent(null, null, null, true, true, false, false, false, false, false);
        ExecutionContext ctx = ExecutionContext.start(intent, "ssafy");
        when(memberTool.getMyProfile(any())).thenReturn(new MemberProfile("김싸피", null, null, null));

        executor.execute(plan(ToolName.MY_PROFILE, ToolName.SEARCH_ATTRACTIONS), ctx);

        verify(attractionTool, never()).searchAttractions(any(), any(), any(), any());
        assertThat(ctx.skipped()).anyMatch(s -> s.contains("관심 지역"));
    }

    @Test
    void 계획의_건너뜀_목록이_결과에_합쳐진다() {
        TravelIntent intent = new TravelIntent(null, null, null, false, false, false, false, false, false, false);
        ExecutionContext ctx = ExecutionContext.start(intent, null);

        executor.execute(new ExecutionPlan(List.of(), List.of("내 관심 지역 조회 : 로그인이 필요해요")), ctx);

        assertThat(ctx.skipped()).containsExactly("내 관심 지역 조회 : 로그인이 필요해요");
        assertThat(ctx.resources().isEmpty()).isTrue();
    }
}
