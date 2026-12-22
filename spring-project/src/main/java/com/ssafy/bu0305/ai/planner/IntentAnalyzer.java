package com.ssafy.bu0305.ai.planner;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.config.AiProperties;
import com.ssafy.bu0305.ai.prompt.Prompts;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** 질문 의도 분석 : 키가 있으면 LLM 구조화 출력(entity), 없거나 실패하면 규칙으로 대체 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IntentAnalyzer {

    private final ChatClient chatClient;
    private final Prompts prompts;
    private final AiProperties aiProps;
    private final RuleBasedIntentAnalyzer rules;

    public TravelIntent analyze(String question) {
        if (!aiProps.available()) {
            return rules.analyze(question);
        }
        try {
            TravelIntent intent = chatClient.prompt()
                    .user(u -> u.text(prompts.intent()).param("question", question))
                    .call().entity(TravelIntent.class);
            return intent == null ? rules.analyze(question) : normalize(intent);
        } catch (RuntimeException e) {
            log.warn("의도 분석 실패, 규칙으로 대체" + ": {}", e.getClass().getSimpleName());
            return rules.analyze(question);
        }
    }

    /** 빈 문자열 → null, 앞뒤 공백 제거 */
    static TravelIntent normalize(TravelIntent i) {
        return new TravelIntent(clean(i.region()), clean(i.keyword()), clean(i.contentType()), i.useMyRegion(),
                i.wantAttractions(), i.wantWeather(), i.wantChargers(), i.wantNearby(), i.wantNews(), i.wantMyPlans());
    }

    private static String clean(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
