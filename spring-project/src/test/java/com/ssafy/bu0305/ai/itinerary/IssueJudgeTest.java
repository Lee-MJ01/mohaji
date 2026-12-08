package com.ssafy.bu0305.ai.itinerary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;

import com.ssafy.bu0305.ai.config.AiProperties;
import com.ssafy.bu0305.ai.itinerary.IssueJudge.JudgedIssue;
import com.ssafy.bu0305.ai.itinerary.RegionScope.Kind;
import com.ssafy.bu0305.model.dto.News;

class IssueJudgeTest {

    private static final NormalizedRequest REQ = new NormalizedRequest(new RegionScope(6, null, "부산", Kind.METRO_CITY),
            LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 2), 2, null, null, List.of(), null, null, List.of(), false);

    private static News news(int id) {
        News n = new News();
        n.setNewsId(id);
        n.setTitle("제목" + id);
        n.setSummary("요약");
        return n;
    }

    private static CandidatePool pool(List<News> news, Map<LocalDate, ItineraryDraft.Weather> weather) {
        return new CandidatePool(List.of(), List.of(), List.of(), weather, news, List.of());
    }

    @Test
    void dropsIgnore() {
        String json = """
                {"issues":[
                 {"kind":"AVOID","target":"해운대","reason":"행사로 붐벼요","sourceType":"NEWS","newsId":1},
                 {"kind":"IGNORE","target":"주식","reason":"무관해요","sourceType":"NEWS","newsId":2},
                 {"kind":"RECOMMEND","target":"박물관","reason":"비가 와요","sourceType":"WEATHER","newsId":null}]}
                """;
        ChatModel model = AiTestSupport.modelReturning(json);
        IssueJudge judge = new IssueJudge(AiTestSupport.client(model), AiTestSupport.prompts(),
                AiTestSupport.available());

        List<JudgedIssue> out = judge.judge(REQ, pool(List.of(news(1), news(2)), Map.of()));

        assertThat(out).extracting(JudgedIssue::kind).containsExactly("AVOID", "RECOMMEND");
        assertThat(out.get(0).newsId()).isEqualTo(1);
    }

    @Test
    void noNewsNoWeather_noLlmCall() {
        ChatClient client = mock(ChatClient.class);
        IssueJudge judge = new IssueJudge(client, AiTestSupport.prompts(), AiTestSupport.available());

        assertThat(judge.judge(REQ, pool(List.of(), Map.of()))).isEmpty();

        verifyNoInteractions(client);
    }

    @Test
    void unparsableOutput_throwsAiStepException() {
        ChatModel model = AiTestSupport.modelReturning("이건 구조가 아니에요");
        IssueJudge judge = new IssueJudge(AiTestSupport.client(model), AiTestSupport.prompts(),
                AiTestSupport.available());

        assertThatThrownBy(() -> judge.judge(REQ, pool(List.of(news(1)), Map.of())))
                .isInstanceOf(AiStepException.class);
    }

    @Test
    void aiUnavailable_throwsAiStepException() {
        ChatModel model = mock(ChatModel.class);
        IssueJudge judge = new IssueJudge(AiTestSupport.client(model), AiTestSupport.prompts(),
                new AiProperties("", "m", 500, 6, 10));

        assertThatThrownBy(() -> judge.judge(REQ, pool(List.of(news(1)), Map.of())))
                .isInstanceOf(AiStepException.class);
        verify(model, never()).call(any(Prompt.class));
    }
}
