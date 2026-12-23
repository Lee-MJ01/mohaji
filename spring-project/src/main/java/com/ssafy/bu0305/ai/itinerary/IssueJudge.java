package com.ssafy.bu0305.ai.itinerary;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.agent.KoreanText;
import com.ssafy.bu0305.ai.config.AiProperties;
import com.ssafy.bu0305.ai.prompt.Prompts;
import com.ssafy.bu0305.model.dto.News;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** ③ 이슈 판단 : 뉴스·날씨에서 피할 것/추천할 것을 LLM 으로 가려낸다. */
@Slf4j
@Component
@RequiredArgsConstructor
public class IssueJudge {

    /** kind : AVOID | RECOMMEND | IGNORE, sourceType : NEWS | WEATHER */
    public record JudgedIssue(String kind, String target, String reason, String sourceType, Integer newsId) {
    }

    /** LLM 구조화 출력 */
    public record Result(List<JudgedIssue> issues) {
    }

    private final ChatClient chatClient;
    private final Prompts prompts;
    private final AiProperties aiProps;

    public List<JudgedIssue> judge(NormalizedRequest req, CandidatePool pool) {
        List<News> news = pool.news() == null ? List.of() : pool.news();
        Map<LocalDate, ItineraryDraft.Weather> weather = pool.weather() == null ? Map.of() : pool.weather();
        if (news.isEmpty() && weather.isEmpty()) {
            return List.of();
        }
        if (!aiProps.available()) {
            throw new AiStepException("AI를 사용할 수 없어요");
        }
        StringBuilder n = new StringBuilder();
        for (News x : news) {
            n.append(x.getNewsId()).append('|').append(nz(x.getTitle())).append('|').append(nz(x.getSummary()))
                    .append('\n');
        }
        StringBuilder w = new StringBuilder();
        weather.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .forEach(e -> w.append(e.getKey()).append('|').append(e.getValue().summary()).append('\n'));
        String period = req.undated() ? "날짜 미정" : req.start() + " ~ " + req.end();
        String request = req.region().name() + ", " + period;
        Result result;
        try {
            result = chatClient.prompt()
                    .user(u -> u.text(prompts.issueJudge())
                            .param("request", request)
                            .param("news", n.length() == 0 ? "없음" : n.toString())
                            .param("weather", w.length() == 0 ? "없음" : w.toString()))
                    .call().entity(Result.class);
        } catch (RuntimeException e) {
            log.warn("이슈 판단 실패" + ": {}", e.getClass().getSimpleName());
            throw new AiStepException("이슈 판단에 실패했어요", e);
        }
        if (result == null || result.issues() == null) {
            throw new AiStepException("이슈 판단 결과가 비어 있어요");
        }
        List<JudgedIssue> out = new ArrayList<>();
        for (JudgedIssue i : result.issues()) {
            if (i == null || i.kind() == null || "IGNORE".equalsIgnoreCase(i.kind().trim())) {
                continue;
            }
            if (i.reason() != null && !KoreanText.isKorean(i.reason())) {
                continue; // 다른 언어로 쓴 설명은 보여 주지 않는다
            }
            out.add(i);
        }
        return out;
    }

    private static String nz(String s) {
        return s == null ? "" : s.replace('\n', ' ').replace('|', '/');
    }
}
