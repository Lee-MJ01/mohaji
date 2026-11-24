package com.ssafy.bu0305.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** application.properties 의 enjoytrip.* 설정 (외부 API 키, 업로드 폴더) */
@ConfigurationProperties(prefix = "enjoytrip")
public record EnjoyTripProperties(Api api, Upload upload) {

    public record Api(String openweatherKey, String dataGoKrKey, boolean mock) {
    }

    public record Upload(String dir) {
    }
}
