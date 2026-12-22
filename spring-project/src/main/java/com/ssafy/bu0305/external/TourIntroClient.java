package com.ssafy.bu0305.external;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.ssafy.bu0305.config.EnjoyTripProperties;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 한국관광공사 detailIntro2 소개정보 클라이언트 (F4·D6).
 * 키가 없거나 권한·통신 오류가 나면 예외나 경고 없이 Optional.empty() 로 조용히 넘어간다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TourIntroClient {

    private static final String URL = "https://apis.data.go.kr/B551011/KorService2/detailIntro2"
            + "?serviceKey={key}&MobileOS=ETC&MobileApp=EnjoyTrip&_type=json"
            + "&contentId={id}&contentTypeId={typeId}&numOfRows=1";

    public record RawIntro(String openHours, String restDate) {
    }

    private final RestClient restClient;
    private final EnjoyTripProperties props;

    public boolean isAvailable() {
        String key = props.api().dataGoKrKey();
        return key != null && !key.isBlank();
    }

    public Optional<RawIntro> fetch(Integer contentId, Integer contentTypeId) {
        String key = props.api().dataGoKrKey();
        if (contentId == null || contentTypeId == null || key == null || key.isBlank()) {
            return Optional.empty();
        }
        try {
            Map<String, Object> res = restClient.get()
                    .uri(URL, key, contentId, contentTypeId)
                    .retrieve()
                    .body(new ParameterizedTypeReference<Map<String, Object>>() {
                    });
            Map<String, Object> item = extractItem(res);
            if (item == null) {
                return Optional.of(new RawIntro(null, null));
            }
            return Optional.of(extractFields(item, contentTypeId));
        } catch (RuntimeException e) {
            log.debug("관광공사 detailIntro2 조회 생략 (contentId={}): {}", contentId, e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> extractItem(Map<String, Object> res) {
        if (res == null) {
            return null;
        }
        Object responseObj = res.get("response");
        if (!(responseObj instanceof Map<?, ?> response)) {
            return null;
        }
        Object headerObj = response.get("header");
        if (headerObj instanceof Map<?, ?> header) {
            Object code = header.get("resultCode");
            if (code != null && !"0000".equals(String.valueOf(code)) && !"00".equals(String.valueOf(code))) {
                return null;
            }
        }
        Object bodyObj = response.get("body");
        if (!(bodyObj instanceof Map<?, ?> body)) {
            return null;
        }
        Object itemsObj = body.get("items");
        if (!(itemsObj instanceof Map<?, ?> items)) {
            return null;
        }
        Object itemObj = items.get("item");
        if (itemObj instanceof List<?> list) {
            if (list.isEmpty() || !(list.get(0) instanceof Map<?, ?>)) {
                return null;
            }
            return (Map<String, Object>) list.get(0);
        }
        if (itemObj instanceof Map<?, ?> map) {
            return (Map<String, Object>) map;
        }
        return null;
    }

    static RawIntro extractFields(Map<String, Object> item, int contentTypeId) {
        return switch (contentTypeId) {
            case 12 -> new RawIntro(str(item, "usetime"), str(item, "restdate"));
            case 14 -> new RawIntro(str(item, "usetimeculture"), str(item, "restdateculture"));
            case 15 -> new RawIntro(str(item, "playtime"), null);
            case 28 -> new RawIntro(str(item, "usetimeleports"), str(item, "restdateleports"));
            case 32 -> new RawIntro(joinLodging(str(item, "checkintime"), str(item, "checkouttime")), null);
            case 38 -> new RawIntro(str(item, "opentime"), str(item, "restdateshopping"));
            case 39 -> new RawIntro(str(item, "opentimefood"), str(item, "restdatefood"));
            default -> new RawIntro(
                    firstNonBlank(item, "usetime", "opentimefood", "opentime", "usetimeculture", "usetimeleports"),
                    firstNonBlank(item, "restdate", "restdatefood", "restdateshopping", "restdateculture",
                            "restdateleports"));
        };
    }

    private static String joinLodging(String in, String out) {
        boolean hasIn = in != null && !in.isBlank();
        boolean hasOut = out != null && !out.isBlank();
        if (hasIn && hasOut) {
            return "입실 " + in.strip() + " / 퇴실 " + out.strip();
        }
        if (hasIn) {
            return "입실 " + in.strip();
        }
        if (hasOut) {
            return "퇴실 " + out.strip();
        }
        return null;
    }

    private static String firstNonBlank(Map<String, Object> item, String... keys) {
        for (String k : keys) {
            String v = str(item, k);
            if (v != null && !v.isBlank()) {
                return v;
            }
        }
        return null;
    }

    private static String str(Map<String, Object> item, String key) {
        Object v = item.get(key);
        if (v == null) {
            return null;
        }
        String s = String.valueOf(v).strip();
        return s.isEmpty() ? null : s;
    }
}
