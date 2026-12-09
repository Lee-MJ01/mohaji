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
import com.ssafy.bu0305.external.PublicParkingClient.PageResult;
import com.ssafy.bu0305.external.PublicParkingClient.PublicParking;
import com.ssafy.bu0305.model.dto.ParkingDtos.ParkingFee;

import lombok.RequiredArgsConstructor;

/**
 * 공공데이터포털 부산광역시 공영주차장 정보 조회 API ({@code BusanPblcPrkngInfoService/getPblcPrkngInfo}, 15004683).
 * 전국주차장정보표준데이터에서 부산 요금이 비어 있는 주차장을 보충하기 위해 같은 {@code DATA_GO_KR_KEY} 로 조회한다.
 */
@Component
@RequiredArgsConstructor
public class BusanParkingClient {

    static final String ENDPOINT = "https://apis.data.go.kr/6260000/BusanPblcPrkngInfoService/getPblcPrkngInfo";
    public static final int DEFAULT_PAGE_SIZE = 1000;

    private final RestClient restClient;

    /** 부산 공영주차장 한 페이지 조회 (전체 약 615곳이라 1000건 기준 1쪽이면 전부 받는다) */
    public PageResult fetchPage(int pageNo, int numOfRows, String serviceKey) {
        int safePage = Math.max(1, pageNo);
        int safeRows = Math.max(1, numOfRows);
        URI uri = UriComponentsBuilder.fromUriString(ENDPOINT)
                .queryParam("serviceKey", serviceKey)
                .queryParam("pageNo", safePage)
                .queryParam("numOfRows", safeRows)
                .queryParam("resultType", "json")
                .build(true)
                .toUri();
        try {
            Map<String, Object> res = restClient.get().uri(uri).retrieve()
                    .body(new ParameterizedTypeReference<Map<String, Object>>() { });
            return parsePage(res);
        } catch (RestClientException e) {
            throw new ExternalApiException("부산 공영주차장 요금 정보를 잠시 불러올 수 없어요.", e);
        }
    }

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
            String name = str(lower.get("pknam"));
            if (name == null) {
                continue;
            }
            String doro = str(lower.get("doroaddr"));
            String jibun = str(lower.get("jibunaddr"));
            Double lat = dbl(lower.get("xcdnt"));
            Double lng = dbl(lower.get("ycdnt"));
            // 일부 행에 위·경도가 뒤바뀌어 있을 경우 한국 좌표 범위 기준으로 보정한다
            if (lat != null && lng != null && lat > 100.0 && lng < 50.0) {
                Double tmp = lat;
                lat = lng;
                lng = tmp;
            }
            ParkingFee fee = parseFee(lower);
            out.add(new PublicParking(name, doro != null ? doro : jibun, lat, lng, fee));
        }
        return new PageResult(out, totalCount > 0 ? totalCount : out.size());
    }

    /**
     * 부산 공영주차장 요금 변환:
     * {@code tenMin}(10분 기본요금), {@code ftDay}(1일권).
     * 10분 요금이 0이고 1일권도 0/비어 있으면 무료로 본다.
     */
    static ParkingFee parseFee(Map<String, Object> m) {
        Integer tenMin = nonNegInt(m.get("tenmin"));
        Integer ftDay = nonNegInt(m.get("ftday"));
        Integer dayFee = ftDay != null && ftDay > 0 ? ftDay : null;

        if (tenMin != null) {
            if (tenMin == 0 && dayFee == null) {
                return new ParkingFee(true, 10, 0, 10, 0, null);
            }
            if (tenMin > 0) {
                return new ParkingFee(false, 10, tenMin, 10, tenMin, dayFee);
            }
        }
        if (dayFee != null) {
            return new ParkingFee(false, null, dayFee, null, null, dayFee);
        }
        return null;
    }

    private static String str(Object o) {
        if (o == null) {
            return null;
        }
        String s = String.valueOf(o).strip();
        return s.isEmpty() || "-".equals(s) ? null : s;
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
        String cleaned = s.replace(",", "").replace("원", "").strip();
        if (cleaned.isEmpty()) {
            return null;
        }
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
