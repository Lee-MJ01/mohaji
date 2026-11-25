package com.ssafy.bu0305.ai.planner;

import java.util.List;

import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.resource.ToolCallRecord;
import com.ssafy.bu0305.ai.resource.ToolResource;
import com.ssafy.bu0305.ai.resource.dto.AttractionInfo;
import com.ssafy.bu0305.ai.resource.dto.MemberProfile;
import com.ssafy.bu0305.ai.tool.AttractionTool;
import com.ssafy.bu0305.ai.tool.EvChargerTool;
import com.ssafy.bu0305.ai.tool.MemberTool;
import com.ssafy.bu0305.ai.tool.NewsTool;
import com.ssafy.bu0305.ai.tool.WeatherTool;

import lombok.RequiredArgsConstructor;

/** 계획을 순서대로 실행 : 같은 Tool 빈의 메서드를 서버가 직접 호출한다 (LLM 개입 없음) */
@Component
@RequiredArgsConstructor
public class PlanExecutor {

    private final MemberTool memberTool;
    private final AttractionTool attractionTool;
    private final WeatherTool weatherTool;
    private final EvChargerTool evChargerTool;
    private final NewsTool newsTool;

    public void execute(ExecutionPlan plan, ExecutionContext ctx) {
        ctx.skipped().addAll(plan.skipped());
        TravelIntent in = ctx.intent();
        for (PlanStep step : plan.steps()) {
            String missing = missingDependency(step.tool(), ctx);
            if (missing != null) {
                ctx.skipped().add(step.tool().label() + " : " + missing);
                continue;
            }
            Object data = switch (step.tool()) {
                case MY_PROFILE -> {
                    MemberProfile p = memberTool.getMyProfile(ctx.toolContext());
                    if (p != null && p.sidoName() != null) {
                        ctx.setRegion(p.sidoName()); // 결과 → 다음 입력
                    }
                    yield p;
                }
                case MY_PLANS -> memberTool.getMyPlans(ctx.toolContext());
                case SEARCH_ATTRACTIONS -> {
                    List<AttractionInfo> list = attractionTool.searchAttractions(ctx.region(), in.keyword(),
                            in.contentType(), ctx.toolContext());
                    if (!list.isEmpty()) {
                        ctx.setAnchor(list.get(0)); // 좌표·번호 확보
                    }
                    yield list;
                }
                case WEATHER -> weatherTool.getWeatherForecast(ctx.anchor().lat(), ctx.anchor().lng(),
                        ctx.toolContext());
                case EV_CHARGERS -> evChargerTool.findEvChargers(ctx.anchor().lat(), ctx.anchor().lng(),
                        ctx.toolContext());
                case NEARBY_PLACES -> attractionTool.getNearbyPlaces(ctx.anchor().no(), ctx.toolContext());
                case NEWS -> newsTool.searchTravelNews(ctx.region(), in.keyword(), ctx.toolContext());
            };
            ToolCallRecord rec = ctx.trace().last();
            if (rec != null) {
                ctx.resources().add(new ToolResource(rec.tool(), rec.input(), rec.success(), rec.summary(), data));
            }
        }
    }

    /** 앞 단계 결과가 없어 이 단계를 부를 수 없으면 그 이유, 괜찮으면 null (불필요한 Tool 호출 방지) */
    private String missingDependency(ToolName tool, ExecutionContext ctx) {
        switch (tool) {
            case NEARBY_PLACES:
                return ctx.anchor() == null ? "앞 단계 결과(관광지)가 없어 호출하지 않았어요" : null;
            case WEATHER:
            case EV_CHARGERS:
                AttractionInfo a = ctx.anchor();
                return a == null || a.lat() == null || a.lng() == null ? "앞 단계 결과(좌표)가 없어 호출하지 않았어요" : null;
            case SEARCH_ATTRACTIONS:
                boolean needsProfileRegion = ctx.intent().useMyRegion() && isBlank(ctx.intent().region());
                return needsProfileRegion && isBlank(ctx.region()) ? "관심 지역을 알 수 없어 호출하지 않았어요" : null;
            default:
                return null;
        }
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
