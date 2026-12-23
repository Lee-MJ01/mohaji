package com.ssafy.bu0305.external;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.ssafy.bu0305.config.EnjoyTripProperties;

class TourOverviewClientTest {

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).ignoreExpectOrder(true).build();
    private final TourOverviewClient client = client("test-key", Duration.ofSeconds(5));

    private TourOverviewClient client(String key, Duration timeout) {
        return new TourOverviewClient(builder.build(), new EnjoyTripProperties(new EnjoyTripProperties.Api("", key, false),
                new EnjoyTripProperties.Upload("./uploads")), timeout);
    }

    private static String body(String overview) {
        return """
                {"response":{"header":{"resultCode":"0000","resultMsg":"OK"},
                 "body":{"items":{"item":[{"contentid":"1","overview":"%s"}]},"totalCount":1}}}""".formatted(overview);
    }

    @AfterEach
    void shutdown() {
        client.shutdown();
    }

    @Test
    void 태그를_뺀_설명을_받고_다시_묻지_않는다() {
        server.expect(ExpectedCount.once(), requestTo(containsString("contentId=126166")))
                .andRespond(withSuccess(body("토함산의 절.<br />\\n신라 때 지었다 &amp; 세계유산"), MediaType.APPLICATION_JSON));

        assertThat(client.fetchAll(List.of(126166))).containsEntry(126166, "토함산의 절. 신라 때 지었다 & 세계유산");
        assertThat(client.fetchAll(List.of(126166))).containsKey(126166);
        server.verify();
    }

    @Test
    void 실패한_곳은_빼고_나머지는_준다() {
        server.expect(requestTo(containsString("contentId=1"))).andRespond(withServerError());
        server.expect(requestTo(containsString("contentId=2"))).andRespond(withSuccess(body("설명"), MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("contentId=3"))).andRespond(withSuccess("<한도 초과/>", MediaType.TEXT_XML));

        assertThat(client.fetchAll(List.of(1, 2, 3))).containsOnlyKeys(2);
    }

    @Test
    void 제한_시간을_넘기면_기다리지_않는다() {
        TourOverviewClient hurried = client("test-key", Duration.ofMillis(100));
        server.expect(requestTo(containsString("contentId=1"))).andRespond(request -> {
            sleep(1500);
            return withSuccess(body("늦은 설명"), MediaType.APPLICATION_JSON).createResponse(request);
        });

        long start = System.nanoTime();
        assertThat(hurried.fetchAll(List.of(1))).isEmpty();
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(1));
        hurried.shutdown();
    }

    @Test
    void 키가_없으면_부르지_않는다() {
        assertThat(client("", Duration.ofSeconds(1)).fetchAll(List.of(1))).isEmpty();
        server.verify();
    }

    @Test
    void 설명은_300자까지() {
        assertThat(TourOverviewClient.clean("가".repeat(400))).hasSize(301).endsWith("…");
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
