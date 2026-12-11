package com.ssafy.bu0305.batch.ai;

import java.net.SocketTimeoutException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatModel.ResponseFormat;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;

import com.ssafy.bu0305.ai.client.AiRateLimiter;
import com.ssafy.bu0305.ai.config.AiProperties;
import com.ssafy.bu0305.batch.config.BriefingProperties;
import com.ssafy.bu0305.batch.domain.BriefingArticle;
import com.ssafy.bu0305.batch.domain.BriefingRegion;
import com.ssafy.bu0305.exception.ApiException;
import com.openai.errors.RateLimitException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BriefingSummarizerTest {

    private final ChatClient client = mock(ChatClient.class, RETURNS_DEEP_STUBS);
    private final ChatClient.ChatClientRequestSpec request = mock(ChatClient.ChatClientRequestSpec.class,
            RETURNS_DEEP_STUBS);
    private final AiRateLimiter limiter = mock(AiRateLimiter.class);
    private final LocalDate date = LocalDate.parse("2026-12-10");
    private final BriefingRegion region = new BriefingRegion(1, 26, "부산", 2, BriefingRegion.Mode.PENDING, null, null);
    private final List<BriefingArticle> articles = List.of(article(2, "바다"), article(1, "축제 {제목}"));

    @Test
    @SuppressWarnings("unchecked")
    void passesLiteralEvidenceJsonAndReturnsSortedRanks() throws Exception {
        response("{\"text\":\"부산 축제와 바다 소식이 소개됐다.\",\"evidenceRanks\":[2,1,2]}");
        clearInvocations(request);
        assertThat(summarizer(true).summarize(date, region, articles).summaryText())
                .isEqualTo("부산 축제와 바다 소식이 소개됐다. [1, 2]");
        verify(limiter).check(BriefingSummarizer.LIMIT_KEY);
        var spec = mock(ChatClient.PromptUserSpec.class, RETURNS_SELF);
        var captor = org.mockito.ArgumentCaptor.forClass(Consumer.class);
        verify(request).user(captor.capture());
        captor.getValue().accept(spec);
        verify(spec).text("{briefingInput}");
        verify(spec).param("briefingInput", "{\"reportDate\":\"2026-12-10\",\"region\":\"부산\",\"articles\":["
                + "{\"rank\":1,\"title\":\"축제 {제목}\",\"excerpt\":\"발췌\"},"
                + "{\"rank\":2,\"title\":\"바다\",\"excerpt\":\"발췌\"}]}");
    }

    @Test
    void requestsJsonObjectFromTheProvider() throws Exception {
        response("{\"text\":\"축제 소식이 소개됐다.\",\"evidenceRanks\":[1]}");
        var prompt = client.prompt().system("system");
        clearInvocations(prompt);

        assertThat(summarizer(true).summarize(date, region, articles).summaryMode())
                .isEqualTo(BriefingRegion.Mode.AI);

        var options = org.mockito.ArgumentCaptor.forClass(OpenAiChatOptions.Builder.class);
        verify(prompt).options(options.capture());
        assertThat(options.getValue().build().getResponseFormat().getType()).isEqualTo(ResponseFormat.Type.JSON_OBJECT);
    }

    @Test
    void noKeyNeverCallsTheModelOrLimiter() throws Exception {
        assertFallback(summarizer(false).summarize(date, region, articles), "NO_KEY");
        verifyNoInteractions(client, limiter);
    }

    @Test
    void classifiesLimiterAndProviderHttp429() throws Exception {
        doThrow(ApiException.tooManyRequests("429")).when(limiter).check(anyString());
        assertFallback(summarizer(true).summarize(date, region, articles), "RATE_LIMIT");
        verifyNoInteractions(client);
        reset(limiter);
        when(modelRequest().user(any(Consumer.class)).call().content())
                .thenThrow(new IllegalStateException(new HttpClientErrorException(HttpStatus.TOO_MANY_REQUESTS)));
        assertFallback(summarizer(true).summarize(date, region, articles), "RATE_LIMIT");
    }

    @Test
    void classifiesTimeout() throws Exception {
        when(modelRequest().user(any(Consumer.class)).call().content())
                .thenThrow(new IllegalStateException(new SocketTimeoutException()));
        assertFallback(summarizer(true).summarize(date, region, articles), "MODEL_ERROR");
    }

    @Test
    void recognizesOpenAiSdkRateLimitAndDoesNotRetryRegion() throws Exception {
        when(modelRequest().user(any(Consumer.class)).call().content())
                .thenThrow(mock(RateLimitException.class));
        assertFallback(summarizer(true).summarize(date, region, articles), "RATE_LIMIT");
        verify(limiter).check(BriefingSummarizer.LIMIT_KEY);
    }

    @ParameterizedTest
    @ValueSource(strings = {" ", "{\"text\":\"제목\",\"evidenceRanks\":[3]}",
            "{\"text\":\"<b>제목</b>\",\"evidenceRanks\":[1]}",
            "{\"text\":\"제목\",\"evidenceRanks\":[1.5]}",
            "{\"text\":\"https://example.org\",\"evidenceRanks\":[1]}",
            "{\"text\":\"제목\",\"evidenceRanks\":[1]}{}"})
    void rejectsInvalidOutput(String malformed) throws Exception {
        response(malformed);
        assertFallback(summarizer(true).summarize(date, region, articles), "INVALID_OUTPUT");
    }

    private BriefingSummarizer summarizer(boolean available) throws Exception {
        return new BriefingSummarizer(client, new AiProperties(available ? "test" : "", "", 0, 0, 10),
                limiter, new BriefingProperties(Path.of("reports"), "", Duration.ZERO),
                new ByteArrayResource("system".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    @Test
    void defaultIntervalFitsTenRequestsAndAdaptsToLowerLimit() {
        assertThat(BriefingSummarizer.interval(Duration.ofSeconds(7), 10)).isEqualTo(Duration.ofSeconds(7));
        assertThat(BriefingSummarizer.interval(Duration.ofSeconds(7), 5)).isGreaterThan(Duration.ofSeconds(12));
        assertThat(BriefingSummarizer.interval(Duration.ZERO, 10)).isZero();
    }

    private void response(String text) {
        when(modelRequest().user(any(Consumer.class)).call().content()).thenReturn(text);
    }

    private ChatClient.ChatClientRequestSpec modelRequest() {
        when(client.prompt().system("system").options(any(OpenAiChatOptions.Builder.class))).thenReturn(request);
        return request;
    }

    private void assertFallback(BriefingRegion result, String reason) {
        assertThat(result.summaryMode()).isEqualTo(BriefingRegion.Mode.FALLBACK);
        assertThat(result.reasonCode()).isEqualTo(reason);
        assertThat(result.summaryText()).isEqualTo("[1] 축제 {제목}\n[2] 바다");
    }

    private BriefingArticle article(int rank, String title) {
        return new BriefingArticle(1, 26, "부산", "hash" + rank, "https://example.org/" + rank, title,
                "출처", "발췌", date.atStartOfDay(), title, rank);
    }
}
