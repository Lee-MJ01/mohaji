package com.ssafy.bu0305.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** enjoytrip.route.* : 길 최적화 (카카오 REST API 키 — 비어 있으면 추정값만) */
@ConfigurationProperties(prefix = "enjoytrip.route")
public record RouteProperties(String kakaoKey) {

    public boolean live() {
        return kakaoKey != null && !kakaoKey.isBlank();
    }
}
