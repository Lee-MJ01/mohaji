package com.ssafy.bu0305.ai.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.ai.chat.model.ToolContext;

import com.ssafy.bu0305.ai.resource.ToolTrace;
import com.ssafy.bu0305.ai.resource.dto.AttractionInfo;
import com.ssafy.bu0305.ai.resource.dto.ChargerSummary;
import com.ssafy.bu0305.ai.resource.dto.MemberProfile;
import com.ssafy.bu0305.ai.resource.dto.NearbyPlaces;
import com.ssafy.bu0305.ai.resource.dto.NewsInfo;
import com.ssafy.bu0305.ai.resource.dto.WeatherInfo;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.DailyWeather;
import com.ssafy.bu0305.model.dto.EvChargerResponse;
import com.ssafy.bu0305.model.dto.EvStation;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.News;
import com.ssafy.bu0305.model.dto.PageResponse;
import com.ssafy.bu0305.model.dto.SearchCondition;
import com.ssafy.bu0305.model.dto.WeatherResponse;
import com.ssafy.bu0305.model.service.AttractionService;
import com.ssafy.bu0305.model.service.EvChargerService;
import com.ssafy.bu0305.model.service.MemberService;
import com.ssafy.bu0305.model.service.NewsService;
import com.ssafy.bu0305.model.service.PlanService;
import com.ssafy.bu0305.model.service.RegionService;
import com.ssafy.bu0305.model.service.WeatherService;
import com.ssafy.bu0305.taste.TasteProfile;
import com.ssafy.bu0305.taste.TasteService;

/** Tool 5종 : 기존 Service 에 위임하고 실행 기록을 남기는지 (Mockito 단위 테스트) */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ToolTests {

    @Mock
    AttractionService attractionService;
    @Mock
    RegionService regionService;
    @Mock
    MemberService memberService;
    @Mock
    PlanService planService;
    @Mock
    TasteService tasteService;
    @Mock
    WeatherService weatherService;
    @Mock
    EvChargerService evChargerService;
    @Mock
    NewsService newsService;

    private static ToolContext ctx(ToolTrace trace, String userId) {
        if (userId == null) {
            return new ToolContext(Map.of(AiToolSupport.TRACE, trace));
        }
        return new ToolContext(Map.of(AiToolSupport.TRACE, trace, AiToolSupport.LOGIN_USER_ID, userId));
    }

    private static Attraction attraction(int no, String title) {
        Attraction a = new Attraction();
        a.setNo(no);
        a.setTitle(title);
        a.setLatitude(35.1);
        a.setLongitude(129.1);
        a.setOverview("가".repeat(300));
        return a;
    }

    // ---------- AttractionTool ----------

    @Test
    void 지역과_유형이름이_코드로_바뀌어_서비스에_전달된다() {
        when(regionService.getSidos()).thenReturn(AiToolSupportTest.sidos());
        when(attractionService.search(any())).thenReturn(new PageResponse<>(List.of(attraction(1, "호텔A")), 1, 1, 5));
        AttractionTool tool = new AttractionTool(attractionService, regionService);
        ToolTrace trace = new ToolTrace();

        List<AttractionInfo> result = tool.searchAttractions("제주", null, "숙박", ctx(trace, null));

        ArgumentCaptor<SearchCondition> cap = ArgumentCaptor.forClass(SearchCondition.class);
        verify(attractionService).search(cap.capture());
        assertThat(cap.getValue().getSidoCode()).isEqualTo(39);
        assertThat(cap.getValue().getContentTypeId()).isEqualTo(32);
        assertThat(cap.getValue().getSize()).isEqualTo(5);
        assertThat(result).hasSize(1);
        assertThat(result.get(0).overview()).hasSizeLessThanOrEqualTo(121); // 120자 + 말줄임
        assertThat(trace.records()).hasSize(1);
        assertThat(trace.records().get(0).success()).isTrue();
    }

    @Test
    void 결과는_최대_5곳() {
        when(regionService.getSidos()).thenReturn(AiToolSupportTest.sidos());
        List<Attraction> seven = List.of(attraction(1, "a"), attraction(2, "b"), attraction(3, "c"),
                attraction(4, "d"), attraction(5, "e"), attraction(6, "f"), attraction(7, "g"));
        when(attractionService.search(any())).thenReturn(new PageResponse<>(seven, 7, 1, 5));

        List<AttractionInfo> result = new AttractionTool(attractionService, regionService)
                .searchAttractions("부산", null, null, ctx(new ToolTrace(), null));

        assertThat(result).hasSize(5);
    }

    @Test
    void 조건이_모두_없으면_추천을_부른다() {
        when(regionService.getSidos()).thenReturn(AiToolSupportTest.sidos());
        when(attractionService.getRecommendations(5)).thenReturn(List.of(attraction(1, "추천")));

        List<AttractionInfo> result = new AttractionTool(attractionService, regionService).searchAttractions(null, null,
                null, ctx(new ToolTrace(), null));

        assertThat(result).hasSize(1);
        verify(attractionService, never()).search(any());
    }

    @Test
    void 서비스_예외는_빈_목록과_실패_기록() {
        when(regionService.getSidos()).thenReturn(AiToolSupportTest.sidos());
        when(attractionService.search(any())).thenThrow(new IllegalStateException("DB 오류"));
        ToolTrace trace = new ToolTrace();

        List<AttractionInfo> result = new AttractionTool(attractionService, regionService).searchAttractions("부산",
                "해운대", null, ctx(trace, null));

        assertThat(result).isEmpty();
        assertThat(trace.records().get(0).success()).isFalse();
        assertThat(trace.records().get(0).summary()).isEqualTo("조회에 실패했어요").doesNotContain("DB 오류");
    }

    @Test
    void 주변_장소는_관광지와_핫플을_함께() {
        when(attractionService.nearbyAttractions(7, 5)).thenReturn(List.of(attraction(8, "이웃")));
        when(attractionService.nearbyHotplaces(7, 5)).thenReturn(List.of());

        NearbyPlaces result = new AttractionTool(attractionService, regionService).getNearbyPlaces(7,
                ctx(new ToolTrace(), null));

        assertThat(result.attractions()).hasSize(1);
        assertThat(result.hotplaces()).isEmpty();
    }

    // ---------- MemberTool ----------

    @Test
    void 비로그인이면_프로필은_null이고_실패로_기록된다() {
        ToolTrace trace = new ToolTrace();

        MemberProfile profile = new MemberTool(memberService, planService, tasteService).getMyProfile(ctx(trace, null));

        assertThat(profile).isNull();
        assertThat(trace.records().get(0).success()).isFalse();
        assertThat(trace.records().get(0).summary()).contains("로그인");
        verify(memberService, never()).getMember(any());
    }

    @Test
    void 로그인하면_이름과_관심지역만_돌려준다() {
        Member m = new Member();
        m.setUserId("ssafy");
        m.setUserName("김싸피");
        m.setEmailId("secret");
        m.setUserPw("pw");
        m.setSidoCode(32);
        m.setSidoName("강원특별자치도");
        when(memberService.getMember("ssafy")).thenReturn(m);

        MemberProfile p = new MemberTool(memberService, planService, tasteService).getMyProfile(ctx(new ToolTrace(), "ssafy"));

        assertThat(p.userName()).isEqualTo("김싸피");
        assertThat(p.sidoName()).isEqualTo("강원특별자치도");
        assertThat(p.toString()).doesNotContain("secret").doesNotContain("pw");
    }

    @Test
    void 내_취향_결과는_유형과_태그와_기존_축_이름을_쓴다() {
        when(tasteService.mine("ssafy")).thenReturn(
                new TasteProfile("ssafy", "느긋한 자연파", List.of("여유", "자연"), Map.of("pace", -80, "nature", 70),
                        "AABBA", null));
        MemberTool tool = new MemberTool(memberService, planService, tasteService);

        assertThat(tool.getMyTaste(ctx(new ToolTrace(), "ssafy")))
                .isEqualTo("유형: 느긋한 자연파, 태그: 여유, 자연, 점수: 여유↔빡빡 -80, 도시↔자연 70");
        assertThat(tool.getMyTaste(ctx(new ToolTrace(), "empty"))).isEqualTo("아직 취향 테스트를 하지 않았어요.");
        ToolTrace guestTrace = new ToolTrace();
        assertThat(tool.getMyTaste(ctx(guestTrace, null))).isEqualTo("로그인이 필요해요.");
        assertThat(guestTrace.last().success()).isFalse();
        verify(tasteService, never()).mine(null);
    }

    // ---------- Weather / EvCharger / News ----------

    @Test
    void 날씨는_좌표로_서비스를_부르고_그대로_담는다() {
        when(weatherService.forecast(35.1, 129.1)).thenReturn(
                WeatherResponse.of(List.of(new DailyWeather(LocalDate.of(2026, 11, 26), -2, 5, 10, "01d", "맑음"))));
        ToolTrace trace = new ToolTrace();

        WeatherInfo w = new WeatherTool(weatherService).getWeatherForecast(35.1, 129.1, ctx(trace, null));

        assertThat(w.available()).isTrue();
        assertThat(w.days()).hasSize(1);
        assertThat(trace.records().get(0).input()).containsEntry("latitude", 35.1).containsEntry("longitude", 129.1);
    }

    @Test
    void 날씨_키가_없으면_available_false를_그대로_전한다() {
        when(weatherService.forecast(anyDouble(), anyDouble()))
                .thenReturn(WeatherResponse.unavailable("지금은 날씨를 볼 수 없어요."));

        WeatherInfo w = new WeatherTool(weatherService).getWeatherForecast(1, 2, ctx(new ToolTrace(), null));

        assertThat(w.available()).isFalse();
        assertThat(w.message()).contains("날씨를 볼 수 없어요");
    }

    @Test
    void 충전소는_가까운_순_5곳과_사용_가능_수를_요약한다() {
        List<EvStation> stations = new java.util.ArrayList<>();
        for (int i = 0; i < 7; i++) {
            stations.add(new EvStation("id" + i, "충전소" + i, "주소", 1, 1, "24시간", "운영사", 2, i % 2, 0, 0, true,
                    7 - i, "ok"));
        }
        when(evChargerService.stations(35.1, 129.1, 3.0)).thenReturn(new EvChargerResponse(true, stations));

        ChargerSummary s = new EvChargerTool(evChargerService).findEvChargers(35.1, 129.1, ctx(new ToolTrace(), null));

        assertThat(s.stationCount()).isEqualTo(7);
        assertThat(s.availableStations()).isEqualTo(3);
        assertThat(s.top()).hasSize(5);
        assertThat(s.top().get(0).distanceKm()).isLessThanOrEqualTo(s.top().get(1).distanceKm());
    }

    @Test
    void 뉴스는_지역코드와_키워드로_5건_조회() {
        when(regionService.getSidos()).thenReturn(AiToolSupportTest.sidos());
        News n = new News();
        n.setTitle("강릉 축제");
        n.setSource("연합뉴스");
        n.setLink("https://example.com/1");
        when(newsService.list(any())).thenReturn(new PageResponse<>(List.of(n), 1, 1, 5));

        List<NewsInfo> list = new NewsTool(newsService, regionService).searchTravelNews("강원", "강릉",
                ctx(new ToolTrace(), null));

        assertThat(list).hasSize(1).first().extracting(NewsInfo::title).isEqualTo("강릉 축제");
        verify(newsService).list(org.mockito.ArgumentMatchers.argThat(c -> c.getSidoCode() != null
                && c.getSidoCode() == 32 && "강릉".equals(c.getKeyword()) && c.getSize() == 5));
    }

    private static double anyDouble() {
        return org.mockito.ArgumentMatchers.anyDouble();
    }

    @SuppressWarnings("unused")
    private static int unusedAnyInt() {
        return anyInt();
    }
}
