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
import com.ssafy.bu0305.model.dto.RouteDtos.Point;
import com.ssafy.bu0305.model.dto.RouteDtos.RouteLeg;

import lombok.RequiredArgsConstructor;

/**
 * 카카오 길찾기 (같은 REST API 키, 헤더 Authorization: KakaoAK {키}).
 * <ul>
 * <li>자동차 : 카카오모빌리티 GET apis-navi.kakaomobility.com/v1/directions (origin·destination = "경도,위도")</li>
 * <li>대중교통 : 카카오맵 GET dapi.kakao.com/v2/routing/publictraffic (start_x 경도, start_y 위도 …)</li>
 * <li>도보 : 카카오맵 GET dapi.kakao.com/v2/routing/walk</li>
 * </ul>
 * 경로가 없으면(결과 없음·너무 가까움 등) null, 호출 자체가 실패하면 ExternalApiException.
 */
@Component
@RequiredArgsConstructor
public class KakaoRouteClient {

    static final String CAR_URL = "https://apis-navi.kakaomobility.com/v1/directions";
    static final String TRANSIT_URL = "https://dapi.kakao.com/v2/routing/publictraffic";
    static final String WALK_URL = "https://dapi.kakao.com/v2/routing/walk";
    /** 구간 하나의 경로선 점 개수 상한 (응답 크기·지도 그리기 부담) */
    static final int MAX_POINTS = 200;

    private final RestClient restClient;

    static final String KEYWORD_URL = "https://dapi.kakao.com/v2/local/search/keyword.json";

    /** 장소 이름 검색 결과 (역·터미널·공항 좌표 찾기) */
    public record Place(String name, double lat, double lng) {
    }

    public RouteLeg route(String mode, Point from, Point to, String key) {
        return withEnds(routeRaw(mode, from, to, key), from, to);
    }

    /**
     * 카카오 로컬 키워드 검색 첫 결과. near 가 있으면 그 주변(radiusM)을 정확도순으로 찾는다. 없으면 null
     */
    public Place keyword(String query, Point near, int radiusM, String key) {
        UriComponentsBuilder b = UriComponentsBuilder.fromUriString(KEYWORD_URL).queryParam("query", query)
                .queryParam("size", 1).queryParam("sort", "accuracy");
        if (near != null) {
            b.queryParam("x", num(near.lng())).queryParam("y", num(near.lat())).queryParam("radius", radiusM);
        }
        return parseKeyword(get(b.encode().build().toUri(), key));
    }

    static Place parseKeyword(Map<String, Object> res) {
        Map<?, ?> d = first(list(res, "documents"));
        if (d == null || d.get("x") == null || d.get("y") == null) {
            return null;
        }
        try {
            return new Place(String.valueOf(d.get("place_name")), Double.parseDouble(String.valueOf(d.get("y"))),
                    Double.parseDouble(String.valueOf(d.get("x"))));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * 대중교통 경로선은 첫 정류장에서 시작하고 마지막 정류장에서 끝난다 (출발지·도착지까지 걷는 구간이 빠져 있음).
     * 지도에서 장소와 이어지도록 출발·도착 좌표를 앞뒤에 붙인다
     */
    static RouteLeg withEnds(RouteLeg r, Point from, Point to) {
        if (r == null || r.path().isEmpty()) {
            return r;
        }
        List<double[]> path = new ArrayList<>(r.path().size() + 2);
        path.add(new double[] { from.lat(), from.lng() });
        path.addAll(r.path());
        path.add(new double[] { to.lat(), to.lng() });
        return new RouteLeg(r.mode(), r.minutes(), r.meters(), r.fare(), path, r.estimated());
    }

    private RouteLeg routeRaw(String mode, Point from, Point to, String key) {
        return switch (mode) {
            case "CAR" -> parseCar(get(UriComponentsBuilder.fromUriString(CAR_URL)
                    .queryParam("origin", xy(from)).queryParam("destination", xy(to))
                    .queryParam("priority", "RECOMMEND").build().toUri(), key));
            case "WALK" -> parseWalk(get(kakaoMap(WALK_URL, from, to), key));
            default -> parseTransit(get(kakaoMap(TRANSIT_URL, from, to), key));
        };
    }

    private URI kakaoMap(String url, Point from, Point to) {
        return UriComponentsBuilder.fromUriString(url)
                .queryParam("start_x", num(from.lng())).queryParam("start_y", num(from.lat()))
                .queryParam("end_x", num(to.lng())).queryParam("end_y", num(to.lat())).build().toUri();
    }

    private Map<String, Object> get(URI uri, String key) {
        try {
            return restClient.get().uri(uri).header("Authorization", "KakaoAK " + key).retrieve()
                    .body(new ParameterizedTypeReference<Map<String, Object>>() { });
        } catch (RestClientException e) {
            throw new ExternalApiException("길찾기 정보를 잠시 불러올 수 없어요.", e);
        }
    }

    // ------------------------------------------------------------------ 응답 해석 (테스트용으로 package 공개)

    /** routes[0].result_code 0 이면 summary.distance(m)·duration(초), 경로는 sections[].roads[].vertexes [x,y,x,y…] */
    static RouteLeg parseCar(Map<String, Object> res) {
        Map<?, ?> route = first(list(res, "routes"));
        if (route == null || toInt(route.get("result_code")) != 0) {
            return null;
        }
        Map<?, ?> summary = map(route.get("summary"));
        List<double[]> path = new ArrayList<>();
        for (Object sec : list(route, "sections")) {
            for (Object road : list(map(sec), "roads")) {
                List<?> v = list(map(road), "vertexes");
                for (int i = 0; i + 1 < v.size(); i += 2) {
                    path.add(new double[] { toDouble(v.get(i + 1)), toDouble(v.get(i)) });
                }
            }
        }
        int toll = toInt(map(summary.get("fare")).get("toll"));
        return new RouteLeg("CAR", minutes(summary.get("duration")), toInt(summary.get("distance")),
                toll > 0 ? toll : null, thin(path), false);
    }

    /** status OK 인 routes 중 totalTime 이 가장 짧은 경로. 경로는 steps[].path.points [[x,y]…] */
    static RouteLeg parseTransit(Map<String, Object> res) {
        if (res == null || !"OK".equals(res.get("status"))) {
            return null;
        }
        Map<?, ?> best = null;
        for (Object r : list(res, "routes")) {
            Map<?, ?> p = map(map(r).get("properties"));
            if (best == null || toInt(p.get("totalTime")) < toInt(map(best.get("properties")).get("totalTime"))) {
                best = map(r);
            }
        }
        if (best == null) {
            return null;
        }
        Map<?, ?> p = map(best.get("properties"));
        List<double[]> path = new ArrayList<>();
        for (Object step : list(best, "steps")) {
            addPoints(path, map(map(step).get("path")));
        }
        return new RouteLeg("TRANSIT", minutes(p.get("totalTime")), toInt(p.get("totalDistance")),
                fare(map(p.get("fare"))), thin(path), false);
    }

    /** status OK 이면 route.properties.totalDistance(m)·totalTime(초), 경로는 legs[].steps[].path.points */
    static RouteLeg parseWalk(Map<String, Object> res) {
        if (res == null || !"OK".equals(res.get("status"))) {
            return null;
        }
        Map<?, ?> route = map(res.get("route"));
        Map<?, ?> p = map(route.get("properties"));
        List<double[]> path = new ArrayList<>();
        for (Object leg : list(route, "legs")) {
            for (Object step : list(map(leg), "steps")) {
                addPoints(path, map(map(step).get("path")));
            }
        }
        return new RouteLeg("WALK", minutes(p.get("totalTime")), toInt(p.get("totalDistance")), null, thin(path), false);
    }

    /** fare.value, 없으면 { min, max } 중 max (넉넉히 잡는다), 둘 다 없으면 null */
    static Integer fare(Map<?, ?> f) {
        for (String k : new String[] { "value", "max", "min" }) {
            if (f.get(k) instanceof Number n && n.intValue() > 0) {
                return n.intValue();
            }
        }
        return null;
    }

    private static void addPoints(List<double[]> path, Map<?, ?> pathNode) {
        for (Object pt : list(pathNode, "points")) {
            if (pt instanceof List<?> xy && xy.size() >= 2) {
                path.add(new double[] { toDouble(xy.get(1)), toDouble(xy.get(0)) }); // [x,y] → [위도, 경도]
            }
        }
    }

    /** 점이 너무 많으면 고르게 솎는다 (처음·끝 점은 남긴다) */
    static List<double[]> thin(List<double[]> path) {
        if (path.size() <= MAX_POINTS) {
            return path;
        }
        List<double[]> out = new ArrayList<>(MAX_POINTS);
        double step = (path.size() - 1) / (double) (MAX_POINTS - 1);
        for (int i = 0; i < MAX_POINTS; i++) {
            out.add(path.get((int) Math.round(i * step)));
        }
        return out;
    }

    private static int minutes(Object seconds) {
        return Math.max(1, (int) Math.round(toInt(seconds) / 60.0));
    }

    private static String xy(Point p) {
        return num(p.lng()) + "," + num(p.lat());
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

    private static Map<?, ?> first(List<?> l) {
        return l.isEmpty() ? null : map(l.get(0));
    }

    private static int toInt(Object o) {
        return o instanceof Number n ? n.intValue() : 0;
    }

    private static double toDouble(Object o) {
        return o instanceof Number n ? n.doubleValue() : 0;
    }
}
