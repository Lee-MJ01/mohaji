package com.ssafy.bu0305.ai.tool;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.resource.dto.MemberProfile;
import com.ssafy.bu0305.ai.resource.dto.PlanSummary;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.Plan;
import com.ssafy.bu0305.model.service.MemberService;
import com.ssafy.bu0305.model.service.PlanService;
import com.ssafy.bu0305.taste.TasteAxis;
import com.ssafy.bu0305.taste.TasteProfile;
import com.ssafy.bu0305.taste.TasteService;

import lombok.RequiredArgsConstructor;

/** 로그인 회원 정보 Tool : 아이디는 ToolContext(세션)에서만 받는다 — LLM 이 정하는 파라미터는 없다 */
@Component
@RequiredArgsConstructor
public class MemberTool {

    private final MemberService memberService;
    private final PlanService planService;
    private final TasteService tasteService;

    @Tool(name = "getMyProfile", description = "로그인한 회원의 이름과 관심 지역(시도·구군)을 조회한다. 내 관심 지역을 알아야 할 때 쓴다. 로그인하지 않았으면 실패한다.")
    public MemberProfile getMyProfile(ToolContext ctx) {
        String userId = AiToolSupport.loginUserId(ctx);
        AiToolSupport.step(ctx, "내 정보를 확인하는 중이에요");
        return AiToolSupport.trace(ctx).record("getMyProfile", AiToolSupport.args(),
                () -> {
                    Member m = requireMember(userId);
                    return new MemberProfile(m.getUserName(), m.getSidoName(), m.getGugunName(), m.getSidoCode());
                },
                p -> p.sidoName() == null ? "관심 지역이 설정되지 않았어요" : "관심 지역 " + p.sidoName(),
                e -> null);
    }

    @Tool(name = "getMyPlans", description = "로그인한 회원의 여행 계획을 최근 5개까지 조회한다. 로그인하지 않았으면 실패한다.")
    public List<PlanSummary> getMyPlans(ToolContext ctx) {
        String userId = AiToolSupport.loginUserId(ctx);
        AiToolSupport.step(ctx, "내 여행 계획을 살펴보는 중이에요");
        return AiToolSupport.trace(ctx).record("getMyPlans", AiToolSupport.args(),
                () -> {
                    Member m = requireMember(userId);
                    List<Plan> plans = planService.mine(m);
                    return plans.stream().limit(5).map(PlanSummary::from).toList();
                },
                list -> list.size() + "개",
                e -> List.of());
    }

    @Tool(name = "getMyTaste", description = "로그인한 회원의 여행 취향 테스트 결과(유형 이름, 성향 태그, 축별 점수)를 조회한다. 취향에 맞는 여행지·일정을 추천할 때 쓴다. 결과가 없으면 없다고 알려 준다.")
    public String getMyTaste(ToolContext ctx) {
        String userId = AiToolSupport.loginUserId(ctx);
        AiToolSupport.step(ctx, "여행 취향을 확인하는 중이에요");
        return AiToolSupport.trace(ctx).record("getMyTaste", AiToolSupport.args(),
                () -> {
                    if (userId == null) {
                        throw ApiException.unauthorized("로그인이 필요해요");
                    }
                    TasteProfile profile = tasteService.mine(userId);
                    if (profile == null) {
                        return "아직 취향 테스트를 하지 않았어요.";
                    }
                    String scores = Arrays.stream(TasteAxis.values())
                            .filter(axis -> profile.scores().containsKey(axis.key()))
                            .map(axis -> axis.left() + "↔" + axis.right() + " " + profile.scores().get(axis.key()))
                            .collect(Collectors.joining(", "));
                    return "유형: " + profile.typeName() + ", 태그: " + String.join(", ", profile.tags())
                            + ", 점수: " + scores;
                },
                result -> "여행 취향 확인",
                e -> userId == null ? "로그인이 필요해요." : "여행 취향을 확인하지 못했어요.");
    }

    private Member requireMember(String userId) {
        if (userId == null) {
            throw ApiException.unauthorized("로그인이 필요해요");
        }
        Member m = memberService.getMember(userId);
        if (m == null) {
            throw new IllegalStateException("회원 정보를 찾을 수 없어요");
        }
        return m;
    }
}
