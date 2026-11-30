package com.ssafy.bu0305.ai.tool;

import java.util.List;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.resource.dto.MemberProfile;
import com.ssafy.bu0305.ai.resource.dto.PlanSummary;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.Plan;
import com.ssafy.bu0305.model.service.MemberService;
import com.ssafy.bu0305.model.service.PlanService;

import lombok.RequiredArgsConstructor;

/** 로그인 회원 정보 Tool : 아이디는 ToolContext(세션)에서만 받는다 — LLM 이 정하는 파라미터는 없다 */
@Component
@RequiredArgsConstructor
public class MemberTool {

    private final MemberService memberService;
    private final PlanService planService;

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

    private Member requireMember(String userId) {
        if (userId == null) {
            throw new IllegalStateException("로그인이 필요해요");
        }
        Member m = memberService.getMember(userId);
        if (m == null) {
            throw new IllegalStateException("회원 정보를 찾을 수 없어요");
        }
        return m;
    }
}
