package com.ssafy.bu0305.ai.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

import com.ssafy.bu0305.ai.config.AiProperties;
import com.ssafy.bu0305.ai.dto.AiChatRequest;
import com.ssafy.bu0305.ai.dto.AiChatResponse;
import com.ssafy.bu0305.ai.planner.ExecutionContext;
import com.ssafy.bu0305.ai.planner.ExecutionPlan;
import com.ssafy.bu0305.ai.planner.IntentAnalyzer;
import com.ssafy.bu0305.ai.planner.PlanExecutor;
import com.ssafy.bu0305.ai.planner.ToolPlanner;
import com.ssafy.bu0305.ai.planner.TravelIntent;
import com.ssafy.bu0305.ai.prompt.Prompts;
import com.ssafy.bu0305.ai.resource.ToolTrace;
import com.ssafy.bu0305.ai.tool.AiToolSupport;
import com.ssafy.bu0305.ai.tool.ToolRegistry;
import com.ssafy.bu0305.exception.ExternalApiException;
import com.ssafy.bu0305.model.dto.Member;

import lombok.RequiredArgsConstructor;

/** Client 역할 : 모드별 흐름 제어 (single / agent = LLM 주도, planner = 서버 주도) */
@Service
@RequiredArgsConstructor
public class TravelAssistant {

    private final ChatClient chatClient;
    private final ToolRegistry toolRegistry;
    private final Prompts prompts;
    private final AiProperties aiProps;
    private final IntentAnalyzer intentAnalyzer;
    private final ToolPlanner toolPlanner;
    private final PlanExecutor planExecutor;
    private final AnswerComposer answerComposer;

    public AiChatResponse chat(AiChatRequest req, Member login) {
        long start = System.currentTimeMillis();
        return switch (req.mode()) {
            case SINGLE -> llmWithTools(req, login, List.of(toolRegistry.get(req.tool())), start);
            case AGENT -> llmWithTools(req, login, toolRegistry.all(), start);
            case PLANNER -> planner(req, login, start);
        };
    }

    /** LLM 주도 : ChatClient 가 자동 등록한 ToolCallingAdvisor 로 Tool 루프를 돈다 */
    private AiChatResponse llmWithTools(AiChatRequest req, Member login, List<Object> tools, long start) {
        if (!aiProps.available()) {
            return AiChatResponse.aiUnavailable(req.mode(), start);
        }
        ToolTrace trace = new ToolTrace();
        Map<String, Object> ctx = new HashMap<>();
        ctx.put(AiToolSupport.TRACE, trace);
        if (login != null) {
            ctx.put(AiToolSupport.LOGIN_USER_ID, login.getUserId());
        }
        try {
            String answer = chatClient.prompt()
                    .system(prompts.agentSystem())
                    .user(u -> u.text("{question}").param("question", req.message()))
                    .tools(tools.toArray())
                    .toolContext(ctx)
                    .call().content();
            return AiChatResponse.of(req.mode(), answer, trace.records(), List.of(), List.of(), true, start);
        } catch (AiDailyBudget.Exhausted e) {
            throw e;
        } catch (RuntimeException e) { // 네트워크·인증·모델 오류
            throw new ExternalApiException("AI 응답을 잠시 받을 수 없어요.", e);
        }
    }

    /** 서버 주도 : 분석(LLM 1회) → 계획(규칙) → 실행(서버) → 답변(LLM 1회, Tool 없음) */
    private AiChatResponse planner(AiChatRequest req, Member login, long start) {
        TravelIntent intent = intentAnalyzer.analyze(req.message()); // 키 없거나 실패 → 규칙
        ExecutionPlan plan = toolPlanner.plan(intent, login != null);
        ExecutionContext ctx = ExecutionContext.start(intent, login == null ? null : login.getUserId());
        planExecutor.execute(plan, ctx);
        String answer = answerComposer.compose(req.message(), ctx.resources(), ctx.skipped());
        return AiChatResponse.of(ChatMode.PLANNER, answer, ctx.trace().records(), plan.stepNames(), ctx.skipped(),
                aiProps.available(), start);
    }
}
