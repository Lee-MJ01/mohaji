package com.ssafy.bu0305.ai.client;

import java.util.List;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.config.AiProperties;
import com.ssafy.bu0305.ai.prompt.Prompts;
import com.ssafy.bu0305.ai.resource.ToolResources;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;

/** Tool 결과(Resource)만 근거로 최종 답변 생성 : LLM 에는 도구를 주지 않아 서버 주도가 유지된다 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AnswerComposer {

    static final String NO_TOOL_ANSWER = "제가 가진 도구(관광지·날씨·충전소·여행 뉴스·내 정보)로는 답할 수 없는 질문이에요. 제공된 자료로는 알 수 없어요.";

    private final ChatClient chatClient;
    private final Prompts prompts;
    private final AiProperties aiProps;
    private final FallbackAnswerFormatter fallback;
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    public String compose(String question, ToolResources resources, List<String> skipped) {
        if (resources.isEmpty() && skipped.isEmpty()) {
            return NO_TOOL_ANSWER;
        }
        if (!aiProps.available()) {
            return fallback.format(resources, skipped);
        }
        try {
            return chatClient.prompt()
                    .system(prompts.system())
                    .user(u -> u.text(prompts.answer())
                            .param("question", question)
                            .param("resources", resources.toPromptJson(jsonMapper))
                            .param("skipped", skipped.isEmpty() ? "없음" : String.join("\n", skipped)))
                    .call().content(); // .tools() 없음 → Tool 루프 없음, 서버 주도 유지
        } catch (RuntimeException e) {
            log.warn("답변 생성 실패, 템플릿 답변으로 대체" + ": {}", e.getClass().getSimpleName());
            return fallback.format(resources, skipped) + "\n\n(AI 응답을 받지 못해 조회 결과만 정리했어요)";
        }
    }
}
