package com.ssafy.bu0305.external;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

import com.ssafy.bu0305.exception.ExternalApiException;

import lombok.RequiredArgsConstructor;

/**
 * 카카오 로컬 (같은 REST API 키, 헤더 Authorization: KakaoAK {키}) — 직접 고른 위치용.
 * <ul>
 * <li>키워드 검색 : GET dapi.kakao.com/v2/local/search/keyword.json (query, x 경도, y 위도, size ≤ 15)</li>
 * <li>좌표 → 주소 : GET dapi.kakao.com/v2/local/geo/coord2address.json (지도 찍기)</li>
 * <li>좌표 → 행정구역 : GET dapi.kakao.com/v2/local/geo/coord2regioncode.json (주소가 없을 때)</li>
 * </ul>
 * 결과 없으면 빈 목록·null, 호출 실패는 ExternalApiException. 응답 해석은 테스트용으로 package 공개.
 */
@Component
@RequiredArgsConstructor
public class KakaoLocalClient {

    static final String KEYWORD_URL = "https://dapi.kakao.com/v2/local/search/keyword.json";
    static final String CATEGORY_URL = "https://dapi.kakao.com/v2/local/search/category.json";
    static final String ADDRESS_URL = "https://dapi.kakao.com/v2/local/geo/coord2address.json";
    static final String REGION_URL = "https://dapi.kakao.com/v2/local/geo/coord2regioncode.json";
    /** 카카오 숙박 분류 코드 */
    static final String LODGING = "AD5";

    private final RestClient restClient;

    /**
     * 검색 결과 한 곳. region1·region2 는 주소 앞 두 마디("경기", "수원시") — 서버가 시도·구군 코드로 바꾼다.
     * distance 는 기준 좌표를 줬을 때 m (아니면 null).
     * group·path 는 카카오 분류 그대로 ("SW8", "교통,수송 > 지하철,전철 > …") — 이름만 같은 가게와 역·관광지를 가를 때 쓴다
     */
    public record LocalPlace(String id, String name, String addr, double lat, double lng, String category,
            boolean lodging, String region1, String region2, Integer distance, String group, String path) {

        public LocalPlace(String id, String name, String addr, double lat, double lng, String category,
                boolean lodging, String region1, String region2, Integer distance) {
            this(id, name, addr, lat, lng, category, lodging, region1, region2, distance, null, null);
        }
    }

    /** 좌표의 주소. name 은 건물 이름(없으면 도로명·지번 주소) */
    public record LocalAddress(String name, String addr, String region1, String region2) {
    }

    /** 카테고리 주변 검색 결과 한 곳 (주차장 PK6 등). distance 는 m */
    public record NearPlace(String id, String name, String addr, double lat, double lng, Integer distance, String placeUrl) {
    }

    public List<LocalPlace> search(String query, Double lat, Double lng, String rect, int size, String key) {
        boolean near = lat != null && lng != null;
        UriComponentsBuilder b = UriComponentsBuilder.fromUriString(KEYWORD_URL).queryParam("query", query)
                .queryParam("size", size).queryParam("sort", near && rect != null ? "distance" : "accuracy");
        if (near) {
            b.queryParam("x", num(lng)).queryParam("y", num(lat));
        }
        if (rect != null) {
            b.queryParam("rect", rect);
        }
        return parseSearch(get(b.encode().build().toUri(), key));
    }

    /** 카테고리로 주변 장소 검색 (예: PK6 주차장). 반경은 최대 20,000m, 거리순 */
    public List<NearPlace> categorySearch(String groupCode, double lat, double lng, int radius, int size, String key) {
        int clampedRadius = Math.max(1, Math.min(20000, radius));
        int clampedSize = Math.max(1, Math.min(15, size));
        URI uri = UriComponentsBuilder.fromUriString(CATEGORY_URL)
                .queryParam("category_group_code", groupCode)
                .queryParam("x", num(lng))
                .queryParam("y", num(lat))
                .queryParam("radius", clampedRadius)
                .queryParam("size", clampedSize)
                .queryParam("sort", "distance")
                .encode().build().toUri();
        return parseCategory(get(uri, key));
    }

    /** 좌표 → 주소 (없으면 행정구역 이름만). 바다처럼 둘 다 없으면 null */
    public LocalAddress reverse(double lat, double lng, String key) {
        URI a = UriComponentsBuilder.fromUriString(ADDRESS_URL).queryParam("x", num(lng)).queryParam("y", num(lat)).build().toUri();
        LocalAddress found = parseAddress(get(a, key));
        if (found != null) {
            return found;
        }
        URI r = UriComponentsBuilder.fromUriString(REGION_URL).queryParam("x", num(lng)).queryParam("y", num(lat)).build().toUri();
        return parseRegion(get(r, key));
    }

    static List<LocalPlace> parseSearch(Map<String, Object> res) {
        List<LocalPlace> out = new ArrayList<>();
        for (Object o : list(res, "documents")) {
            Map<?, ?> d = map(o);
            Double x = dbl(d.get("x"));
            Double y = dbl(d.get("y"));
            String name = str(d.get("place_name"));
            if (x == null || y == null || name == null) {
                continue;
            }
            String jibun = str(d.get("address_name"));
            String road = str(d.get("road_address_name"));
            String[] parts = (jibun != null ? jibun : road != null ? road : "").split("\\s+");
            String path = str(d.get("category_name"));
            String category = path;
            if (category != null && category.contains(">")) {
                category = category.substring(category.lastIndexOf('>') + 1).strip();
            }
            String group = str(d.get("category_group_code"));
            Double dist = dbl(d.get("distance"));
            out.add(new LocalPlace(str(d.get("id")), name, road != null ? road : jibun, y, x, category,
                    LODGING.equals(group), part(parts, 0), part(parts, 1),
                    dist == null ? null : (int) Math.round(dist), group, path));
        }
        return out;
    }

    static List<NearPlace> parseCategory(Map<String, Object> res) {
        List<NearPlace> out = new ArrayList<>();
        for (Object o : list(res, "documents")) {
            Map<?, ?> d = map(o);
            Double x = dbl(d.get("x"));
            Double y = dbl(d.get("y"));
            String name = str(d.get("place_name"));
            if (x == null || y == null || name == null) {
                continue;
            }
            String jibun = str(d.get("address_name"));
            String road = str(d.get("road_address_name"));
            Double dist = dbl(d.get("distance"));
            out.add(new NearPlace(str(d.get("id")), name, road != null ? road : jibun, y, x,
                    dist == null ? null : (int) Math.round(dist), str(d.get("place_url"))));
        }
        return out;
    }

    static LocalAddress parseAddress(Map<String, Object> res) {
        List<?> docs = list(res, "documents");
        if (docs.isEmpty()) {
            return null;
        }
        Map<?, ?> d = map(docs.get(0));
        Map<?, ?> road = map(d.get("road_address"));
        Map<?, ?> jibun = map(d.get("address"));
        Map<?, ?> src = jibun.isEmpty() ? road : jibun;
        if (src.isEmpty()) {
            return null;
        }
        String roadAddr = str(road.get("address_name"));
        String addr = roadAddr != null ? roadAddr : str(jibun.get("address_name"));
        String building = str(road.get("building_name"));
        return new LocalAddress(building != null ? building : addr, addr, str(src.get("region_1depth_name")),
                str(src.get("region_2depth_name")));
    }

    /** 행정구역 : B(법정동) 우선 */
    static LocalAddress parseRegion(Map<String, Object> res) {
        Map<?, ?> pick = null;
        for (Object o : list(res, "documents")) {
            Map<?, ?> d = map(o);
            if (pick == null || "B".equals(str(d.get("region_type")))) {
                pick = d;
            }
        }
        if (pick == null || str(pick.get("region_1depth_name")) == null) {
            return null;
        }
        String addr = str(pick.get("address_name"));
        return new LocalAddress(addr, addr, str(pick.get("region_1depth_name")), str(pick.get("region_2depth_name")));
    }

    private Map<String, Object> get(URI uri, String key) {
        try {
            return restClient.get().uri(uri).header("Authorization", "KakaoAK " + key).retrieve()
                    .body(new ParameterizedTypeReference<Map<String, Object>>() { });
        } catch (RestClientException e) {
            throw new ExternalApiException("장소 정보를 잠시 불러올 수 없어요.", e);
        }
    }

    private static String part(String[] parts, int i) {
        return i < parts.length && !parts[i].isBlank() ? parts[i] : null;
    }

    private static String num(double v) {
        return String.format(Locale.ROOT, "%.7f", v);
    }

    private static Map<?, ?> map(Object o) {
        return o instanceof Map<?, ?> m ? m : Map.of();
    }

    private static List<?> list(Map<?, ?> m, String key) {
        return m != null && m.get(key) instanceof List<?> l ? l : List.of();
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
            return n.doubleValue();
        }
        try {
            return o == null || String.valueOf(o).isBlank() ? null : Double.valueOf(String.valueOf(o));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
