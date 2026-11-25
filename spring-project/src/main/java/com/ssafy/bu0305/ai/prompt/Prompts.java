package com.ssafy.bu0305.ai.prompt;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

/** classpath:prompts/*.st 템플릿 보관 (Prompt 역할). 본문에는 {변수} 외의 중괄호를 쓰지 않는다 */
@Component
public class Prompts {

    private final String system;
    private final String agentSystem;
    private final String intent;
    private final String answer;

    public Prompts(@Value("classpath:prompts/system.st") Resource system,
            @Value("classpath:prompts/agent-system.st") Resource agentSystem,
            @Value("classpath:prompts/intent.st") Resource intent,
            @Value("classpath:prompts/answer.st") Resource answer) {
        this.system = read(system);
        this.agentSystem = read(agentSystem);
        this.intent = read(intent);
        this.answer = read(answer);
    }

    public String system() {
        return system;
    }

    public String agentSystem() {
        return agentSystem;
    }

    public String intent() {
        return intent;
    }

    public String answer() {
        return answer;
    }

    private static String read(Resource resource) {
        try {
            return resource.getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("프롬프트 템플릿을 읽지 못했어요: " + resource, e);
        }
    }
}
