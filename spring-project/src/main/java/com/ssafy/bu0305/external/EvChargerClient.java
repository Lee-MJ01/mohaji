package com.ssafy.bu0305.external;

import java.io.InputStream;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

import com.ssafy.bu0305.exception.ExternalApiException;
import com.ssafy.bu0305.model.dto.RawCharger;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;

/** 한국환경공단 전기자동차 충전소 정보(getChargerInfo) 호출 + 샘플 JSON 로더 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EvChargerClient {

    private static final String ENDPOINT = "https://apis.data.go.kr/B552584/EvCharger/getChargerInfo";

    private final RestClient restClient;
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    /**
     * 시도(zcode) 전체 충전기. serviceKey 는 공공데이터포털의 "Encoding" 키를 그대로 넣고
     * build(true) 로 다시 인코딩되지 않게 한다 (이중 인코딩 → SERVICE_KEY_IS_NOT_REGISTERED 방지)
     */
    public List<RawCharger> fetch(String zcode, String serviceKey) {
        URI uri = UriComponentsBuilder.fromUriString(ENDPOINT)
                .queryParam("serviceKey", serviceKey).queryParam("pageNo", 1).queryParam("numOfRows", 9999)
                .queryParam("zcode", zcode).queryParam("dataType", "JSON").build(true).toUri();
        try {
            Map<String, Object> res = restClient.get().uri(uri).retrieve()
                    .body(new ParameterizedTypeReference<Map<String, Object>>() { });
            return parse(res);
        } catch (RestClientException e) {
            throw new ExternalApiException("충전소 정보를 잠시 불러올 수 없어요.", e);
        }
    }

    /** classpath:sample/ev-sample.json (실제 응답과 같은 구조) */
    public List<RawCharger> loadSample() {
        try (InputStream in = new ClassPathResource("sample/ev-sample.json").getInputStream()) {
            Map<String, Object> res = jsonMapper.readValue(in, new tools.jackson.core.type.TypeReference<Map<String, Object>>() { });
            return parse(res);
        } catch (Exception e) {
            log.error("샘플 충전소 데이터를 읽지 못했어요", e);
            return List.of();
        }
    }

    /** items.item 또는 response.body.items.item 구조를 모두 허용 */
    @SuppressWarnings("unchecked")
    static List<RawCharger> parse(Map<String, Object> res) {
        Object node = res;
        if (res != null && res.get("response") instanceof Map<?, ?> r && r.get("body") instanceof Map<?, ?> b) {
            node = b;
        }
        List<RawCharger> out = new ArrayList<>();
        if (node instanceof Map<?, ?> m && m.get("items") instanceof Map<?, ?> items && items.get("item") instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof Map<?, ?> row) {
                    Map<String, Object> r = (Map<String, Object>) row;
                    out.add(new RawCharger(s(r, "statId"), s(r, "statNm"), s(r, "chgerId"), s(r, "chgerType"), s(r, "addr"),
                            s(r, "lat"), s(r, "lng"), s(r, "useTime"), s(r, "busiNm"), s(r, "stat"), s(r, "statUpdDt")));
                }
            }
        }
        return out;
    }

    private static String s(Map<String, Object> m, String k) {
        Object v = m.get(k);
        return v == null ? null : String.valueOf(v);
    }
}
