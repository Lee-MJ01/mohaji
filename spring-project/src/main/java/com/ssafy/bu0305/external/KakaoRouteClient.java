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
import com.ssafy.bu0305.model.dto.RouteDtos.RouteOption;
import com.ssafy.bu0305.model.dto.RouteDtos.RouteStep;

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

    /** 대중교통 후보 상한 (카카오는 15개까지 준다) */
    static final int MAX_TRANSIT_OPTIONS = 10;
    private static final String[][] CAR_PRIORITIES = { { "RECOMMEND", "추천" }, { "TIME", "최단 시간" }, { "DISTANCE", "최단 거리" } };
    private static final String[][] WALK_MODES = { { "BROAD_FIRST", "넓은 길 우선" }, { "SHORTEST", "최단 경로" }, { "ACCESSIBLE", "편안한 길" } };

    /**
     * 한 구간의 경로 후보들 (이동 방법 고르기). 대중교통은 한 번 호출로 받은 경로 전부(시간순 10개까지),
     * 자동차는 추천·최단 시간·최단 거리, 도보는 넓은 길·최단·편안한 길 (같은 결과는 하나로)
     */
    public List<RouteOption> options(String mode, Point from, Point to, String key) {
        List<RouteOption> out = new ArrayList<>();
        switch (mode) {
            case "CAR" -> {
                for (String[] p : CAR_PRIORITIES) {
                    RouteOption o = parseCarOption(get(UriComponentsBuilder.fromUriString(CAR_URL)
                            .queryParam("origin", xy(from)).queryParam("destination", xy(to))
                            .queryParam("priority", p[0]).build().toUri(), key), p[1]);
                    addDistinct(out, o, from, to);
                }
            }
            case "WALK" -> {
                for (String[] w : WALK_MODES) {
                    URI uri = UriComponentsBuilder.fromUri(kakaoMap(WALK_URL, from, to)).queryParam("route_mode", w[0]).build().toUri();
                    addDistinct(out, parseWalkOption(get(uri, key), w[1]), from, to);
                }
            }
            default -> parseTransitOptions(get(kakaoMap(TRANSIT_URL, from, to), key))
                    .forEach(o -> out.add(withEnds(o, from, to)));
        }
        return out;
    }

    /** 시간·거리가 같은 후보는 하나만 (추천과 최단 시간이 같은 경로인 경우가 많다) */
    private static void addDistinct(List<RouteOption> out, RouteOption o, Point from, Point to) {
        if (o != null && out.stream().noneMatch(x -> x.minutes() == o.minutes() && x.meters() == o.meters())) {
            out.add(withEnds(o, from, to));
        }
    }

    static RouteOption withEnds(RouteOption o, Point from, Point to) {
        if (o.path().isEmpty()) {
            return o;
        }
        List<double[]> path = new ArrayList<>(o.path().size() + 2);
        path.add(new double[] { from.lat(), from.lng() });
        path.addAll(o.path());
        path.add(new double[] { to.lat(), to.lng() });
        return new RouteOption(o.mode(), o.label(), o.minutes(), o.meters(), o.fare(), o.taxiFare(), o.transfers(),
                o.walkMinutes(), o.steps(), path, o.estimated());
    }

    /** 대중교통 경로 전부 : 걷기·지하철·버스 단계, 환승, 걷는 시간 (시간순 10개까지) */
    static List<RouteOption> parseTransitOptions(Map<String, Object> res) {
        if (res == null || !"OK".equals(res.get("status"))) {
            return List.of();
        }
        List<RouteOption> out = new ArrayList<>();
        for (Object r : list(res, "routes")) {
            Map<?, ?> route = map(r);
            Map<?, ?> p = map(route.get("properties"));
            List<RouteStep> steps = new ArrayList<>();
            List<double[]> path = new ArrayList<>();
            int walkSec = 0;
            for (Object s : list(route, "steps")) {
                Map<?, ?> sp = map(map(s).get("properties"));
                String type = String.valueOf(sp.get("type"));
                List<?> stops = list(sp, "stops");
                List<String> names = new ArrayList<>();
                for (Object v : list(sp, "vehicles")) {
                    Object n = map(v).get("name");
                    if (n != null && !names.contains(String.valueOf(n))) {
                        names.add(String.valueOf(n));
                    }
                }
                if ("WALKING".equals(type)) {
                    walkSec += toInt(sp.get("time"));
                }
                steps.add(new RouteStep(type, names.isEmpty() ? null : String.join("/", names),
                        stops.isEmpty() ? null : String.valueOf(map(stops.get(0)).get("name")),
                        stops.isEmpty() ? null : String.valueOf(map(stops.get(stops.size() - 1)).get("name")),
                        minutes(sp.get("time")), toInt(sp.get("distance")), stops.isEmpty() ? null : stops.size() - 1));
                addPoints(path, map(map(s).get("path")));
            }
            String label = switch (String.valueOf(p.get("type"))) {
                case "SUBWAY" -> "지하철";
                case "BUS" -> "버스";
                default -> "버스+지하철";
            };
            out.add(new RouteOption("TRANSIT", label, minutes(p.get("totalTime")), toInt(p.get("totalDistance")),
                    fare(map(p.get("fare"))), null, toInt(p.get("transfers")), (int) Math.round(walkSec / 60.0), steps, thin(path), false));
        }
        out.sort(java.util.Comparator.comparingInt(RouteOption::minutes));
        return out.size() > MAX_TRANSIT_OPTIONS ? new ArrayList<>(out.subList(0, MAX_TRANSIT_OPTIONS)) : out;
    }

    static RouteOption parseCarOption(Map<String, Object> res, String label) {
        RouteLeg r = parseCar(res);
        if (r == null) {
            return null;
        }
        Map<?, ?> route = first(list(res, "routes"));
        int taxi = toInt(map(map(route.get("summary")).get("fare")).get("taxi"));
        return new RouteOption("CAR", label, r.minutes(), r.meters(), r.fare(), taxi > 0 ? taxi : null, null, null, roadSteps(route, r.meters()), r.path(), false);
    }

    /** 자동차 경로 설명 : 큰 도로만 지나는 순서대로 ("경부고속도로 → 중부내륙고속도로") */
    static final int ROAD_MIN_METERS = 3000;
    static final int MAX_ROAD_STEPS = 6;

    /**
     * sections[].roads[] 의 name·distance·duration 으로 "어떤 길로 가는지" 단계를 만든다 (type = "ROAD").
     * 같은 이름이 이어지면 하나로 합치고, 이름 없는 길과 짧은 길(3km 또는 전체의 5% 미만)은 뺀다. 6개까지, 긴 길 위주
     */
    static List<RouteStep> roadSteps(Map<?, ?> route, int totalMeters) {
        List<String> names = new ArrayList<>();
        List<int[]> sums = new ArrayList<>(); // [meters, seconds]
        for (Object sec : list(route, "sections")) {
            for (Object road : list(map(sec), "roads")) {
                Map<?, ?> rd = map(road);
                Object n = rd.get("name");
                String name = n == null ? "" : String.valueOf(n).trim();
                int m = toInt(rd.get("distance"));
                int s = toInt(rd.get("duration"));
                if (!names.isEmpty() && names.get(names.size() - 1).equals(name)) {
                    int[] last = sums.get(sums.size() - 1);
                    last[0] += m;
                    last[1] += s;
                } else {
                    names.add(name);
                    sums.add(new int[] { m, s });
                }
            }
        }
        int min = Math.max(ROAD_MIN_METERS, totalMeters / 20);
        List<Integer> keep = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            if (!names.get(i).isEmpty() && sums.get(i)[0] >= min) {
                keep.add(i);
            }
        }
        // 너무 많으면 긴 길 6개만 (지나는 순서는 유지)
        if (keep.size() > MAX_ROAD_STEPS) {
            List<Integer> longest = keep.stream().sorted((a, b) -> sums.get(b)[0] - sums.get(a)[0]).limit(MAX_ROAD_STEPS).sorted().toList();
            keep = new ArrayList<>(longest);
        }
        List<RouteStep> out = new ArrayList<>();
        for (int i : keep) {
            out.add(new RouteStep("ROAD", names.get(i), null, null, (int) Math.round(sums.get(i)[1] / 60.0), sums.get(i)[0], null));
        }
        return out;
    }

    static RouteOption parseWalkOption(Map<String, Object> res, String label) {
        RouteLeg r = parseWalk(res);
        return r == null ? null : new RouteOption("WALK", label, r.minutes(), r.meters(), null, null, null, r.minutes(), List.of(), r.path(), false);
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
