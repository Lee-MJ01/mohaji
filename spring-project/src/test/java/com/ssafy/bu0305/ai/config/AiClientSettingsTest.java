package com.ssafy.bu0305.ai.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.model.openai.autoconfigure.OpenAiChatAutoConfiguration;
import org.springframework.ai.model.tool.autoconfigure.ToolCallingAutoConfiguration;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import com.ssafy.bu0305.ai.client.AiDailyBudget;
import com.sun.net.httpserver.HttpServer;

/** application.properties 의 AI 호출 설정이 실제로 적용되는지 확인한다. 이름이 틀리면 오류 없이 기본값(60초, 재시도 3번)으로 돈다. */
class AiClientSettingsTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withPropertyValues("GMS_API_KEY=test", "AI_REASONING_EFFORT=none")
            .withConfiguration(AutoConfigurations.of(ToolCallingAutoConfiguration.class, OpenAiChatAutoConfiguration.class));

    @Test
    void 추론_강도와_제한_시간이_설정에_들어간다() {
        runner.run(context -> {
            assertThat(context.getEnvironment().getProperty("spring.ai.openai.timeout")).isEqualTo("20s");
            assertThat(context.getBean(OpenAiChatModel.class).getOptions().getReasoningEffort()).isEqualTo("none");
        });
    }

    @Test
    void 도구_입력은_엄격_모드로_보내고_모델과_추론_강도는_그대로다() throws Exception {
        AtomicReference<String> sent = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            sent.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(400, -1);
            exchange.close();
        });
        server.start();
        try {
            runner.withPropertyValues("AI_BASE_URL=http://127.0.0.1:" + server.getAddress().getPort() + "/v1", "AI_CHAT_MODEL=test-model")
                    .run(context -> {
                        ChatClient client = new AiConfig().chatClient(ChatClient.builder(context.getBean(OpenAiChatModel.class)),
                                mock(AiDailyBudget.class));
                        assertThatThrownBy(() -> client.prompt().user("안녕").tools(new Sample()).call().content())
                                .isInstanceOf(RuntimeException.class);
                        assertThat(sent.get().replace(" ", "")).contains("\"strict\":true", "\"reasoning_effort\":\"none\"",
                                "\"model\":\"test-model\"", "\"additionalProperties\":false");
                    });
        } finally {
            server.stop(0);
        }
    }

    static class Sample {

        @Tool(description = "시험용")
        String find(String region, Integer count) {
            return region + count;
        }
    }

    @Test
    void 응답이_없으면_제한_시간에_끊고_두_번만_다시_건다() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/", exchange -> {
            calls.incrementAndGet();
            try {
                Thread.sleep(20_000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        server.start();
        try {
            runner.withPropertyValues("AI_BASE_URL=http://127.0.0.1:" + server.getAddress().getPort() + "/v1",
                    "spring.ai.openai.timeout=300ms").run(context -> {
                        long start = System.nanoTime();
                        assertThatThrownBy(() -> context.getBean(OpenAiChatModel.class).call("안녕")).isInstanceOf(RuntimeException.class);
                        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(15));
                        assertThat(calls).hasValue(3);
                    });
        } finally {
            server.stop(0);
        }
    }
}
