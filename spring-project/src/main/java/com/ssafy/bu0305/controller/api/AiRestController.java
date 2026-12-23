package com.ssafy.bu0305.controller.api;

import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.bu0305.ai.client.AiRateLimiter;
import com.ssafy.bu0305.ai.client.ChatMode;
import com.ssafy.bu0305.ai.client.TravelAssistant;
import com.ssafy.bu0305.ai.config.AiProperties;
import com.ssafy.bu0305.ai.dto.AiChatRequest;
import com.ssafy.bu0305.ai.dto.AiChatResponse;
import com.ssafy.bu0305.ai.recommend.PlaceRecommender;
import com.ssafy.bu0305.ai.recommend.RecommendRequest;
import com.ssafy.bu0305.ai.recommend.RecommendResponse;
import com.ssafy.bu0305.ai.scope.TravelScope;
import com.ssafy.bu0305.ai.scope.TravelScope.Verdict;
import com.ssafy.bu0305.ai.tool.ToolRegistry;
import com.ssafy.bu0305.auth.LoginMember;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Member;

import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** AI 여행 도우미 (12회차) : 단일·다중 Tool 대화, Tool 목록, 연결 상태, 화면 속 AI 추천 */
@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
public class AiRestController {

    private static final int RECOMMEND_MAX_QUERY = 200;

    private final TravelAssistant travelAssistant;
    private final ToolRegistry toolRegistry;
    private final AiRateLimiter rateLimiter;
    private final AiProperties aiProps;
    private final PlaceRecommender placeRecommender;

    @PostMapping("/recommend")
    public RecommendResponse recommend(@RequestBody(required = false) RecommendRequest req,
            @LoginMember(required = false) Member login, HttpSession session) {
        String query = req == null || req.query() == null ? "" : req.query().trim();
        if (query.isEmpty()) {
            throw ApiException.badRequest("무엇을 찾는지 알려 주세요.");
        }
        if (query.length() > RECOMMEND_MAX_QUERY) {
            throw ApiException.badRequest("질문은 200자 이하로 입력해 주세요.");
        }
        Verdict verdict = TravelScope.judge(query);
        if (verdict != Verdict.OFF_TOPIC && verdict != Verdict.SMALL_TALK) { // 규칙으로 답하는 말은 AI 를 부르지 않는다
            rateLimiter.checkGuest(login, session.getId());
        }
        rateLimiter.check(session.getId());
        return placeRecommender.recommend(req);
    }

    @PostMapping("/chat")
    public AiChatResponse chat(@Valid @RequestBody AiChatRequest req, @LoginMember(required = false) Member login,
            HttpSession session) {
        if (req.mode() == ChatMode.SINGLE && (req.tool() == null || req.tool().isBlank())) {
            throw ApiException.badRequest("단일 Tool 모드는 도구를 골라 주세요.");
        }
        rateLimiter.checkGuest(login, session.getId());
        rateLimiter.check(session.getId());
        return travelAssistant.chat(req, login);
    }

    @GetMapping("/tools")
    public List<ToolRegistry.ToolInfo> tools() {
        return toolRegistry.describe();
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        return Map.of("aiAvailable", aiProps.available(), "model", aiProps.model() == null ? "" : aiProps.model());
    }
}
