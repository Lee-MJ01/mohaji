package com.ssafy.bu0305.ai.agent;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.chat.DraftStore;
import com.ssafy.bu0305.ai.config.AiProperties;
import com.ssafy.bu0305.ai.itinerary.ItineraryDraft;
import com.ssafy.bu0305.ai.itinerary.StepListener;
import com.ssafy.bu0305.ai.prompt.Prompts;
import com.ssafy.bu0305.ai.resource.ToolTrace;
import com.ssafy.bu0305.ai.tool.AiToolSupport;
import com.ssafy.bu0305.ai.tool.ToolRegistry;
import com.ssafy.bu0305.model.dto.Member;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 대화 에이전트 : 기억(이전 메시지)과 모든 도구를 붙여 ChatClient 를 한 번 부른다.
 * 기억 저장은 여기서 하지 않는다 (ChatStreamService 가 메시지당 한 번만 저장한다).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TravelAgent {

    private static final DateTimeFormatter TODAY = DateTimeFormatter.ofPattern("yyyy-MM-dd (E)", Locale.KOREAN);
    static final String EMPTY_ANSWER = "답을 만들지 못했어요. 한 번만 더 말씀해 주세요.";

    private final ChatClient chatClient;
    private final ToolRegistry toolRegistry;
    private final Prompts prompts;
    private final AiProperties aiProps;
    private final Clock clock;

    /** history 는 이번 메시지 이전의 사용자·도우미 메시지(최근 20개). 예외는 호출한 쪽이 처리한다 */
    public AgentReply reply(String conversationId, String message, Member login, List<Message> history,
            DraftStore drafts, StepListener steps) {
        ToolTrace trace = new ToolTrace(aiProps.maxToolCalls());
        AtomicReference<ItineraryDraft> draftHolder = new AtomicReference<>();
        Map<String, Object> ctx = new HashMap<>();
        ctx.put(AiToolSupport.TRACE, trace);
        ctx.put(AiToolSupport.STEPS, steps);
        ctx.put(AiToolSupport.DRAFTS, drafts);
        ctx.put(AiToolSupport.CONVERSATION_ID, conversationId);
        ctx.put(AiToolSupport.DRAFT_HOLDER, draftHolder);
        ctx.put(AiToolSupport.USER_MESSAGE, message);
        if (login != null) {
            ctx.put(AiToolSupport.LOGIN_USER_ID, login.getUserId());
        }
        StringBuilder systemText = new StringBuilder(prompts.travelAgentSystem())
                .append("\n오늘은 ").append(LocalDate.now(clock).format(TODAY)).append("이다. '이번 주말', '다음 달' 같은 말은 이 날짜로 계산한다.");
        List<Message> nonSystemHistory = new ArrayList<>();
        if (history != null) {
            for (Message m : history) {
                if (m instanceof SystemMessage sm) {
                    if (sm.getText() != null && !sm.getText().isBlank()) {
                        systemText.append("\n\n").append(sm.getText());
                    }
                } else {
                    nonSystemHistory.add(m);
                }
            }
        }
        String answer = chatClient.prompt()
                .system(systemText.toString())
                .messages(nonSystemHistory)
                .user(u -> u.text("{question}").param("question", message))
                .tools(toolRegistry.all().toArray())
                .toolContext(ctx)
                .call().content();
        trace.records().forEach(r -> log.debug("도구 {} 성공={} {}ms", r.tool(), r.success(), r.elapsedMs()));
        ItineraryDraft draft = draftHolder.get();
        return new AgentReply(answer == null || answer.isBlank() ? EMPTY_ANSWER : answer,
                draft == null ? null : draft.draftId());
    }
}
