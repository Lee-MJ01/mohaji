package com.ssafy.bu0305.config;

import java.time.Duration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** 외부 API 호출용 RestClient (연결 3초, 읽기 5초 타임아웃) */
@Configuration
public class RestClientConfig {

    @Bean
    RestClient restClient() {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(Duration.ofSeconds(3));
        f.setReadTimeout(Duration.ofSeconds(5));
        return RestClient.builder().requestFactory(f)
                .defaultHeader("User-Agent", "EnjoyTrip/1.0 (SSAFY study project)").build();
    }
}
