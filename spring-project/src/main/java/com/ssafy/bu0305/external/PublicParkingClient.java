package com.ssafy.bu0305.external;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

import com.ssafy.bu0305.exception.ExternalApiException;
import com.ssafy.bu0305.model.dto.ParkingDtos.ParkingFee;

import lombok.RequiredArgsConstructor;

/**
 * 공공데이터포털 전국주차장정보표준데이터 Open API ({@code tn_pubr_prkplce_info_api}).
 * 같은 {@code DATA_GO_KR_KEY} 를 사용하며, 실제 응답(최상위 {@code header/body})과
 * {@code response.header/body} 래핑 형태, {@code items} 배열·{@code items.item} 구조를 모두 해석한다.
 */
@Component
@RequiredArgsConstructor
public class PublicParkingClient {

    static final String ENDPOINT = "https://api.data.go.kr/openapi/tn_pubr_prkplce_info_api";
    public static final int DEFAULT_PAGE_SIZE = 1000;

    private final RestClient restClient;

    /** 공공데이터 주차장 한 건 */
    public record PublicParking(String name, String addr, Double lat, Double lng, ParkingFee fee) {
    }

    /** 페이지 단위 조회 결과 (전체 건수 포함) */
    public record PageResult(List<PublicParking> items, int totalCount) {
    }

    /** 표준데이터 한 페이지 조회 (pageNo 1부터, 기본 numOfRows=1000) */
    public PageResult fetchPage(int pageNo, int numOfRows, String serviceKey) {
        int safePage = Math.max(1, pageNo);
        int safeRows = Math.max(1, numOfRows);
        URI uri = UriComponentsBuilder.fromUriString(ENDPOINT)
                .queryParam("serviceKey", serviceKey)
                .queryParam("pageNo", safePage)
                .queryParam("numOfRows", safeRows)
                .queryParam("type", "json")
                .build(true)
                .toUri();
        try {
            Map<String, Object> res = restClient.get().uri(uri).retrieve()
                    .body(new ParameterizedTypeReference<Map<String, Object>>() { });
            return parsePage(res);
        } catch (RestClientException e) {
            throw new ExternalApiException("주차장 요금 정보를 잠시 불러올 수 없어요.", e);
        }
    }

    /** 최상위 header/body 또는 response.header/body 응답을 모두 해석한다 */
    static List<PublicParking> parse(Map<String, Object> res) {
        return parsePage(res).items();
    }

    /**
     * 최상위 {@code header/body} 와 {@code response.header/body} 둘 다 읽는다.
     * {@code resultCode} 가 "00" 이 아니면(예: "03" NODATA_ERROR) 빈 페이지 결과를 돌려준다.
     */
    @SuppressWarnings("unchecked")
    static PageResult parsePage(Map<String, Object> res) {
        if (res == null) {
            return new PageResult(List.of(), 0);
        }
        Map<?, ?> root = res.get("response") instanceof Map<?, ?> r ? r : res;
        Map<?, ?> header = root.get("header") instanceof Map<?, ?> h ? h : Map.of();
        Object code = header.get("resultCode");
        if (code != null && !"00".equals(String.valueOf(code).trim())) {
            return new PageResult(List.of(), 0);
        }
        Map<?, ?> body = root.get("body") instanceof Map<?, ?> b ? b : Map.of();
        Integer total = nonNegInt(body.get("totalCount"));
        int totalCount = total != null ? total : 0;

        Object items = body.get("items");
        List<Object> raw;
        if (items instanceof List<?> list) {
            raw = (List<Object>) list;
        } else if (items instanceof Map<?, ?> im) {
            Object item = im.get("item");
            raw = item instanceof List<?> l ? (List<Object>) l : item instanceof Map<?, ?> one ? List.of(one) : List.of();
        } else {
            return new PageResult(List.of(), totalCount);
        }

        List<PublicParking> out = new ArrayList<>();
        for (Object o : raw) {
            if (!(o instanceof Map<?, ?> row)) {
                continue;
            }
            Map<String, Object> lower = new HashMap<>();
            row.forEach((k, v) -> lower.put(String.valueOf(k).toLowerCase(Locale.ROOT), v));
            String name = str(lower.get("prkplcenm"));
            if (name == null) {
                continue;
            }
            String road = str(lower.get("rdnmadr"));
            String jibun = str(lower.get("lnmadr"));
            Double lat = dbl(lower.get("latitude"));
            Double lng = dbl(lower.get("longitude"));
            ParkingFee fee = parseFee(lower);
            out.add(new PublicParking(name, road != null ? road : jibun, lat, lng, fee));
        }
        return new PageResult(out, totalCount > 0 ? totalCount : out.size());
    }

    static ParkingFee parseFee(Map<String, Object> m) {
        String info = str(m.get("parkingchrgeinfo"));
        Boolean free = null;
        if (info != null) {
            if (info.contains("무료") && !info.contains("유료") && !info.contains("혼합")) {
                free = true;
            } else if (info.contains("유료") || info.contains("혼합")) {
                free = false;
            }
        }
        Integer basicMin = nonNegInt(m.get("basictime"));
        Integer basicFee = nonNegInt(m.get("basiccharge"));
        Integer unitMin = nonNegInt(m.get("addunittime"));
        Integer unitFee = nonNegInt(m.get("addunitcharge"));
        Integer dayFee = nonNegInt(m.get("daycmmtkt"));

        if (Boolean.TRUE.equals(free)) {
            return new ParkingFee(true, basicMin, basicFee != null ? basicFee : 0, unitMin, unitFee, dayFee);
        }
        // 유료/불명인데 기본요금 정보가 없으면 요금 계산 불가 → null
        if (basicFee == null) {
            return null;
        }
        return new ParkingFee(free, basicMin, basicFee, unitMin, unitFee, dayFee);
    }

    private static String str(Object o) {
        if (o == null) {
            return null;
        }
        String s = String.valueOf(o).strip();
        return s.isEmpty() ? null : s;
    }

    private static Double dbl(Object o) {
        if (o instanceof Number n) {
            double v = n.doubleValue();
            return Double.isFinite(v) ? v : null;
        }
        String s = str(o);
        if (s == null) {
            return null;
        }
        try {
            double v = Double.parseDouble(s);
            return Double.isFinite(v) ? v : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Integer nonNegInt(Object o) {
        if (o instanceof Number n) {
            int v = n.intValue();
            return v >= 0 ? v : null;
        }
        String s = str(o);
        if (s == null) {
            return null;
        }
        String cleaned = s.replace(",", "");
        try {
            double v = Double.parseDouble(cleaned);
            if (!Double.isFinite(v) || v < 0 || v > Integer.MAX_VALUE) {
                return null;
            }
            return (int) Math.round(v);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
