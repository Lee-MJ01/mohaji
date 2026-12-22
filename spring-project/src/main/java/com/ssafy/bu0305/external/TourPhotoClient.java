package com.ssafy.bu0305.external;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.ssafy.bu0305.config.EnjoyTripProperties;
import com.ssafy.bu0305.util.TtlCache;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** 한국관광공사 detailImage2 사진 (선택 기능) : 키가 없거나 실패하면 빈 목록, 하루 캐시 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TourPhotoClient {

    private static final String URL = "https://apis.data.go.kr/B551011/KorService2/detailImage2"
            + "?serviceKey={key}&MobileOS=ETC&MobileApp=EnjoyTrip&_type=json&contentId={id}&imageYN=Y&numOfRows=10";

    private final RestClient restClient;
    private final EnjoyTripProperties props;
    private final TtlCache<Integer, List<String>> cache = new TtlCache<>(Duration.ofDays(1), 1000);

    public List<String> images(Integer contentId) {
        String key = props.api().dataGoKrKey();
        if (contentId == null || key == null || key.isBlank()) {
            return List.of();
        }
        try {
            return cache.get(contentId, () -> fetch(contentId, key));
        } catch (RuntimeException e) {
            log.warn("관광공사 사진 조회 실패 ({}): {}", contentId, e.getClass().getSimpleName());
            return List.of();
        }
    }

    @SuppressWarnings("unchecked")
    private List<String> fetch(int contentId, String key) {
        Map<String, Object> res = restClient.get().uri(URL, key, contentId).retrieve()
                .body(new ParameterizedTypeReference<Map<String, Object>>() { });
        List<String> urls = new ArrayList<>();
        Object body = ((Map<String, Object>) ((Map<String, Object>) res.get("response")).get("body")).get("items");
        if (body instanceof Map<?, ?> items && items.get("item") instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof Map<?, ?> m && m.get("originimgurl") instanceof String url && !url.isBlank()) {
                    urls.add(url);
                }
            }
        }
        return urls;
    }
}
