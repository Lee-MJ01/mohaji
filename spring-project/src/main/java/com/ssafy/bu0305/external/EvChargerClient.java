package com.ssafy.bu0305.external;

import java.io.InputStream;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

import com.ssafy.bu0305.exception.ExternalApiException;
import com.ssafy.bu0305.model.dto.RawCharger;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/** 한국환경공단 전기자동차 충전소 정보(getChargerInfo) 호출 + 샘플 JSON 로더 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EvChargerClient {

    private static final String ENDPOINT = "https://apis.data.go.kr/B552584/EvCharger/getChargerInfo";
    private static final int PAGE_SIZE = 9999;
    /** 결과가 없으면 items 가 빈 문자열로 온다 */
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(DeserializationFeature.ACCEPT_EMPTY_STRING_AS_NULL_OBJECT)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES).build();

    private final RestClient restClient;

    /** 응답 가운데 쓰는 부분만 읽는다 (한 쪽이 약 8MB 라 전체를 Map 으로 만들지 않는다) */
    record Page(int totalCount, Items items) {
        List<RawCharger> rows() {
            return items == null || items.item() == null ? List.of() : items.item();
        }
    }

    record Items(List<RawCharger> item) {
    }

    /**
     * 시군구(zscode 5자리) 전체 충전기. 한 번에 9,999건까지만 주므로 남은 쪽도 이어 받는다.
     * serviceKey 는 공공데이터포털의 "Encoding" 키를 그대로 넣고
     * build(true) 로 다시 인코딩되지 않게 한다 (이중 인코딩 → SERVICE_KEY_IS_NOT_REGISTERED 방지)
     */
    public List<RawCharger> fetch(String zscode, String serviceKey) {
        List<RawCharger> out = new ArrayList<>();
        for (int page = 1;; page++) {
            Page res = fetchPage(zscode, serviceKey, page);
            out.addAll(res.rows());
            if (res.rows().isEmpty() || (long) page * PAGE_SIZE >= res.totalCount()) {
                return out;
            }
        }
    }

    private Page fetchPage(String zscode, String serviceKey, int page) {
        URI uri = UriComponentsBuilder.fromUriString(ENDPOINT)
                .queryParam("serviceKey", serviceKey).queryParam("pageNo", page).queryParam("numOfRows", PAGE_SIZE)
                .queryParam("zcode", zscode.substring(0, 2)).queryParam("zscode", zscode)
                .queryParam("dataType", "JSON").build(true).toUri();
        try {
            return restClient.get().uri(uri).exchange((req, res) -> {
                if (res.getStatusCode().isError()) {
                    throw new ExternalApiException("충전소 정보를 잠시 불러올 수 없어요.", null);
                }
                return read(res.getBody());
            });
        } catch (RestClientException | JacksonException e) {
            throw new ExternalApiException("충전소 정보를 잠시 불러올 수 없어요.", e);
        }
    }

    static Page read(InputStream in) {
        return JSON.readValue(in, Page.class);
    }

    /** classpath:sample/ev-sample.json (실제 응답과 같은 구조) */
    public List<RawCharger> loadSample() {
        try (InputStream in = new ClassPathResource("sample/ev-sample.json").getInputStream()) {
            return read(in).rows();
        } catch (Exception e) {
            log.error("샘플 충전소 데이터를 읽지 못했어요", e);
            return List.of();
        }
    }
}
