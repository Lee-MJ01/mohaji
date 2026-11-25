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
import com.ssafy.bu0305.ai.tool.ToolRegistry;
import com.ssafy.bu0305.auth.LoginMember;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Member;

import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** AI 여행 도우미 (12회차) : 단일·다중 Tool 대화, Tool 목록, 연결 상태 */
@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
public class AiRestController {

    private final TravelAssistant travelAssistant;
    private final ToolRegistry toolRegistry;
    private final AiRateLimiter rateLimiter;
    private final AiProperties aiProps;

    @PostMapping("/chat")
    public AiChatResponse chat(@Valid @RequestBody AiChatRequest req, @LoginMember(required = false) Member login,
            HttpSession session) {
        if (req.mode() == ChatMode.SINGLE && (req.tool() == null || req.tool().isBlank())) {
            throw ApiException.badRequest("단일 Tool 모드는 도구를 골라 주세요.");
        }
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
