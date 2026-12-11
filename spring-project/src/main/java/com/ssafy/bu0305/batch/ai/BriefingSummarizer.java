package com.ssafy.bu0305.batch.ai;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CancellationException;
import java.util.concurrent.locks.ReentrantLock;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatModel.ResponseFormat;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientResponseException;

import com.openai.errors.RateLimitException;
import com.ssafy.bu0305.ai.client.AiRateLimiter;
import com.ssafy.bu0305.ai.config.AiProperties;
import com.ssafy.bu0305.batch.config.BriefingProperties;
import com.ssafy.bu0305.batch.domain.BriefingArticle;
import com.ssafy.bu0305.batch.domain.BriefingRegion;
import com.ssafy.bu0305.batch.domain.BriefingSelection;
import com.ssafy.bu0305.exception.ApiException;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

@Component
@Slf4j
public class BriefingSummarizer {

    static final String LIMIT_KEY = "batch:regionalTravelBriefing";
    private static final Pattern MARKUP_OR_URL = Pattern.compile(
            "(?i)[<>\\x60]|\\*\\*|__|\\[[^]]+]\\s*\\(|(?:https?://|www\\.)|(?m)^\\s*(?:#{1,6}|[-*])\\s");

    private final ChatClient client;
    private final AiProperties properties;
    private final AiRateLimiter limiter;
    private final String systemPrompt;
    private final Duration interval;
    private final ReentrantLock modelLock = new ReentrantLock(true);
    private Long lastAttempt;
    private final JsonMapper json = JsonMapper.builder().enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();

    public BriefingSummarizer(ChatClient client, AiProperties properties, AiRateLimiter limiter,
            BriefingProperties briefingProperties,
            @Value("classpath:prompts/batch/briefing-system.txt") Resource systemPrompt) throws IOException {
        this.client = client;
        this.properties = properties;
        this.limiter = limiter;
        this.interval = interval(briefingProperties.aiInterval(), properties.rateLimitPerMinute());
        this.systemPrompt = systemPrompt.getContentAsString(StandardCharsets.UTF_8).strip();
    }

    public BriefingRegion summarize(LocalDate date, BriefingRegion region, List<BriefingArticle> articles) {
        var input = articles.stream().sorted(Comparator.comparingInt(BriefingArticle::rankNo))
                .limit(BriefingSelection.MAX_PER_REGION)
                .map(article -> new InputArticle(article.rankNo(), cut(article.cleanTitle(), 300),
                        cut(article.excerpt(), 160))).toList();
        if (!properties.available()) {
            return fallback(region, input, "NO_KEY");
        }
        String prompt = json.writeValueAsString(new Input(date.toString(), region.regionName(), input));
        String response;
        try {
            response = request(prompt);
        } catch (RuntimeException e) {
            return fallback(region, input, failureReason(e));
        }
        if (Thread.currentThread().isInterrupted()) {
            throw new CancellationException("Briefing model call interrupted");
        }
        String summary = validatedText(response, input.stream().map(InputArticle::rank).collect(Collectors.toSet()));
        if (summary == null) {
            return fallback(region, input, "INVALID_OUTPUT");
        }
        return result(region, BriefingRegion.Mode.AI, null, summary);
    }

    private String request(String prompt) {
        try {
            modelLock.lockInterruptibly();
            try {
                if (lastAttempt != null && !interval.isZero()) {
                    long remaining = interval.toNanos() - (System.nanoTime() - lastAttempt);
                    if (remaining > 0) {
                        Thread.sleep(Duration.ofNanos(remaining));
                    }
                }
                limiter.check(LIMIT_KEY);
                lastAttempt = System.nanoTime();
                var options = OpenAiChatOptions.builder()
                        .responseFormat(ResponseFormat.builder().type(ResponseFormat.Type.JSON_OBJECT).build());
                return client.prompt().system(systemPrompt).options(options).user(user -> user.text("{briefingInput}")
                        .param("briefingInput", prompt)).call().content();
            } finally {
                modelLock.unlock();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CancellationException("Briefing model call interrupted");
        }
    }

    static Duration interval(Duration configured, int limit) {
        if (configured.isZero() || limit <= 0) {
            return configured;
        }
        // The limiter retains timestamps exactly sixty seconds old.
        Duration minimum = Duration.ofMillis(60_000L / limit + 1);
        return configured.compareTo(minimum) >= 0 ? configured : minimum;
    }

    private String failureReason(RuntimeException error) {
        boolean rateLimited = false;
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof InterruptedException || cause instanceof CancellationException
                    || Thread.currentThread().isInterrupted()) {
                throw new CancellationException("Briefing model call interrupted");
            }
            rateLimited |= cause instanceof RateLimitException
                    || (cause instanceof ApiException api && api.getStatus().value() == 429)
                    || (cause instanceof RestClientResponseException http && http.getStatusCode().value() == 429);
        }
        return rateLimited ? "RATE_LIMIT" : "MODEL_ERROR";
    }

    private String validatedText(String response, Set<Integer> validRanks) {
        if (response == null || response.isBlank()) {
            return null;
        }
        try {
            var root = json.readTree(response);
            if (!root.isObject() || root.size() != 2 || !root.path("text").isString()
                    || !root.path("evidenceRanks").isArray() || root.path("evidenceRanks").isEmpty()) {
                return null;
            }
            String text = root.path("text").asString().strip();
            if (text.isBlank() || text.codePointCount(0, text.length()) > 240 || MARKUP_OR_URL.matcher(text).find()
                    || text.codePoints().anyMatch(Character::isISOControl)) {
                return null;
            }
            var evidence = new TreeSet<Integer>();
            for (var rank : root.path("evidenceRanks")) {
                if (!rank.isIntegralNumber() || !rank.canConvertToInt() || !validRanks.contains(rank.intValue())) {
                    return null;
                }
                evidence.add(rank.intValue());
            }
            return text + " " + evidence;
        } catch (JacksonException e) {
            return null;
        }
    }

    private BriefingRegion fallback(BriefingRegion region, List<InputArticle> input, String reason) {
        log.warn("Briefing summary fallback: briefingId={}, regionCode={}, reason={}",
                region.briefingId(), region.regionCode(), reason);
        String text = input.stream().map(article -> "[" + article.rank() + "] " + article.title())
                .collect(Collectors.joining("\n"));
        return result(region, BriefingRegion.Mode.FALLBACK, reason, text);
    }

    private BriefingRegion result(BriefingRegion region, BriefingRegion.Mode mode, String reason, String text) {
        return new BriefingRegion(region.briefingId(), region.regionCode(), region.regionName(), region.articleCount(),
                mode, reason, text);
    }

    private String cut(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.codePointCount(0, text.length()) <= max ? text : text.substring(0, text.offsetByCodePoints(0, max));
    }

    private record Input(String reportDate, String region, List<InputArticle> articles) { }
    private record InputArticle(int rank, String title, String excerpt) { }
}
