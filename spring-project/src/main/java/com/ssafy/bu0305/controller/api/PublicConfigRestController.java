package com.ssafy.bu0305.controller.api;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 프론트엔드가 브라우저에서 안전하게 쓸 수 있는 공개 설정을 내려준다.
 * 비밀 REST 키나 서버 전용 값은 절대 포함하지 않는다.
 */
@RestController
@RequestMapping("/api/config")
public class PublicConfigRestController {

    private final String kakaoJsKey;

    public PublicConfigRestController(@Value("${enjoytrip.kakao.js-key:${KAKAO_JS_KEY:}}") String kakaoJsKey) {
        this.kakaoJsKey = kakaoJsKey == null || kakaoJsKey.isBlank() ? null : kakaoJsKey.trim();
    }

    @GetMapping("/public")
    public Map<String, Object> publicConfig() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("kakaoJsKey", kakaoJsKey);
        return body;
    }
}
