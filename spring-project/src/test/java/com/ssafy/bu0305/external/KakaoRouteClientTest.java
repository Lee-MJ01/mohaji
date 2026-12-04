package com.ssafy.bu0305.external;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.model.dto.RouteDtos.RouteLeg;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** 카카오 문서의 예시 응답 구조로 파싱 확인 */
class KakaoRouteClientTest {

    private final JsonMapper json = JsonMapper.builder().build();

    private Map<String, Object> read(String s) {
        return json.readValue(s, new TypeReference<Map<String, Object>>() { });
    }

    @Test
    void 자동차_요약과_경로선() {
        RouteLeg r = KakaoRouteClient.parseCar(read("""
                { "trans_id": "x", "routes": [ { "result_code": 0, "result_msg": "길찾기 성공",
                  "summary": { "fare": { "taxi": 22200, "toll": 1500 }, "distance": 19032, "duration": 3494 },
                  "sections": [ { "distance": 19032, "duration": 3494,
                    "roads": [ { "vertexes": [127.1, 37.4, 127.2, 37.5] }, { "vertexes": [127.3, 37.6] } ] } ] } ] }
                """));
        assertEquals("CAR", r.mode());
        assertEquals(58, r.minutes()); // 3494초
        assertEquals(19032, r.meters());
        assertEquals(1500, r.fare());  // 통행료
        assertEquals(3, r.path().size());
        assertArrayEquals(new double[] { 37.4, 127.1 }, r.path().get(0)); // [위도, 경도]
    }

    @Test
    void 자동차_결과_없음은_null() {
        assertNull(KakaoRouteClient.parseCar(read("{ \"routes\": [ { \"result_code\": 104, \"result_msg\": \"5m 이내\" } ] }")));
    }

    @Test
    void 대중교통은_가장_빠른_경로와_요금() {
        RouteLeg r = KakaoRouteClient.parseTransit(read("""
                { "status": "OK", "routes": [
                  { "properties": { "type": "BUS", "totalDistance": 5013, "totalTime": 2115, "transfers": 0, "fare": { "value": 1350 } },
                    "steps": [ { "path": { "points": [ [127.11, 37.39], [127.12, 37.40] ] } } ] },
                  { "properties": { "type": "SUBWAY", "totalDistance": 6000, "totalTime": 1500, "transfers": 1, "fare": { "value": 1450 } },
                    "steps": [ { "path": { "points": [ [127.11, 37.39] ] } }, { "path": { "points": [ [127.13, 37.41] ] } } ] } ] }
                """));
        assertEquals(25, r.minutes());
        assertEquals(1450, r.fare());
        assertEquals(2, r.path().size());
        assertArrayEquals(new double[] { 37.41, 127.13 }, r.path().get(1));
        assertNull(KakaoRouteClient.parseTransit(read("{ \"status\": \"EQUAL_POINTS\" }")));
    }

    @Test
    void 대중교통_요금이_min_max로_오면_max() {
        assertEquals(2100, KakaoRouteClient.fare(java.util.Map.of("min", 1550, "max", 2100)));
        assertEquals(1350, KakaoRouteClient.fare(java.util.Map.of("value", 1350)));
        assertNull(KakaoRouteClient.fare(java.util.Map.of()));
    }

    @Test
    void 경로선_앞뒤에_출발_도착_좌표를_붙인다() {
        RouteLeg r = new RouteLeg("TRANSIT", 10, 1000, null, List.of(new double[] { 37.566, 126.982 }), false);
        RouteLeg w = KakaoRouteClient.withEnds(r, new com.ssafy.bu0305.model.dto.RouteDtos.Point(37.5663, 126.9779),
                new com.ssafy.bu0305.model.dto.RouteDtos.Point(37.4979, 127.0276));
        assertEquals(3, w.path().size());
        assertArrayEquals(new double[] { 37.5663, 126.9779 }, w.path().get(0));
        assertArrayEquals(new double[] { 37.4979, 127.0276 }, w.path().get(2));
        assertNull(KakaoRouteClient.withEnds((RouteLeg) null, null, null));
    }

    @Test
    void 키워드_검색_첫_결과() {
        KakaoRouteClient.Place p = KakaoRouteClient.parseKeyword(read("""
                { "documents": [ { "place_name": "서울역", "x": "126.97070335253385", "y": "37.55406888733184" } ], "meta": {} }
                """));
        assertEquals("서울역", p.name());
        assertEquals(37.55406888733184, p.lat());
        assertNull(KakaoRouteClient.parseKeyword(read("{ \"documents\": [] }")));
    }

    @Test
    void 대중교통_후보는_단계_환승_걷는_시간까지_시간순으로() {
        List<com.ssafy.bu0305.model.dto.RouteDtos.RouteOption> list = KakaoRouteClient.parseTransitOptions(read("""
                { "status": "OK", "routes": [
                  { "properties": { "type": "BUS", "totalDistance": 5013, "totalTime": 2160, "transfers": 0, "fare": { "value": 1500 } },
                    "steps": [
                      { "properties": { "type": "WALKING", "distance": 300, "time": 360 }, "path": { "points": [ [127.11, 37.39] ] } },
                      { "properties": { "type": "BUS", "distance": 4500, "time": 1500, "stops": [ { "name": "경복궁" }, { "name": "중간" }, { "name": "광장시장" } ],
                        "vehicles": [ { "name": "7212", "type": "간선" }, { "name": "7212", "type": "간선" }, { "name": "1020", "type": "지선" } ] },
                        "path": { "points": [ [127.12, 37.40] ] } } ] },
                  { "properties": { "type": "SUBWAY", "totalDistance": 6000, "totalTime": 1980, "transfers": 1, "fare": { "min": 1550, "max": 1650 } },
                    "steps": [ { "properties": { "type": "SUBWAY", "distance": 6000, "time": 1980, "stops": [ { "name": "경복궁" }, { "name": "종로5가" } ],
                      "vehicles": [ { "name": "3호선" } ] } } ] } ] }
                """));
        assertEquals(2, list.size());
        assertEquals("지하철", list.get(0).label());          // 33분이 먼저
        assertEquals(33, list.get(0).minutes());
        assertEquals(1650, list.get(0).fare());
        assertEquals(1, list.get(0).transfers());
        var bus = list.get(1);
        assertEquals("버스", bus.label());
        assertEquals(6, bus.walkMinutes());
        assertEquals("WALKING", bus.steps().get(0).type());
        var ride = bus.steps().get(1);
        assertEquals("7212/1020", ride.name());                // 같은 노선은 한 번만
        assertEquals("경복궁", ride.from());
        assertEquals("광장시장", ride.to());
        assertEquals(2, ride.stops());
    }

    @Test
    void 자동차_후보는_택시_요금까지() {
        var o = KakaoRouteClient.parseCarOption(read("""
                { "routes": [ { "result_code": 0, "summary": { "fare": { "taxi": 14200, "toll": 0 }, "distance": 11831, "duration": 2700 },
                  "sections": [ { "roads": [ { "vertexes": [127.0, 37.5, 127.1, 37.6] } ] } ] } ] }
                """), "추천");
        assertEquals("추천", o.label());
        assertEquals(45, o.minutes());
        assertEquals(14200, o.taxiFare());
        assertNull(o.fare());
    }

    @Test
    void 자동차_후보는_큰_도로를_지나는_순서대로_이어지는_같은_길은_합친다() {
        var o = KakaoRouteClient.parseCarOption(read("""
                { "routes": [ { "result_code": 0, "summary": { "fare": { "taxi": 0, "toll": 20900 }, "distance": 400000, "duration": 18000 },
                  "sections": [
                    { "roads": [ { "name": "세종대로", "distance": 1200, "duration": 300, "vertexes": [] },
                                 { "name": "경부고속도로", "distance": 150000, "duration": 5400, "vertexes": [] } ] },
                    { "roads": [ { "name": "경부고속도로", "distance": 90000, "duration": 3300, "vertexes": [] },
                                 { "name": "", "distance": 30000, "duration": 900, "vertexes": [] },
                                 { "name": "중앙고속도로", "distance": 120000, "duration": 4800, "vertexes": [] },
                                 { "name": "해운대로", "distance": 8800, "duration": 1300, "vertexes": [] } ] } ] } ] }
                """), "추천");
        // 세종대로(1.2km)·이름 없는 길은 빼고, 해운대로(8.8km)는 전체의 5%(20km) 미만이라 뺀다. 경부고속도로 두 조각은 하나로
        assertEquals(List.of("경부고속도로", "중앙고속도로"), o.steps().stream().map(s -> s.name()).toList());
        assertEquals(240000, o.steps().get(0).meters());
        assertEquals(145, o.steps().get(0).minutes());
        assertEquals("ROAD", o.steps().get(0).type());
    }

    @Test
    void 도보() {
        RouteLeg r = KakaoRouteClient.parseWalk(read("""
                { "status": "OK", "route": { "properties": { "totalDistance": 4025, "totalTime": 3914 },
                  "legs": [ { "steps": [ { "path": { "points": [ [127.11, 37.39], [127.111, 37.391] ] } } ] } ] } }
                """));
        assertEquals("WALK", r.mode());
        assertEquals(65, r.minutes());
        assertNull(r.fare());
        assertEquals(2, r.path().size());
        assertNull(KakaoRouteClient.parseWalk(read("{ \"status\": \"TOO_FAR_AWAY\" }")));
    }

    @Test
    void 경로선_점이_많으면_솎되_처음과_끝은_남긴다() {
        List<double[]> path = new ArrayList<>();
        for (int i = 0; i < 1001; i++) {
            path.add(new double[] { i, i });
        }
        List<double[]> t = KakaoRouteClient.thin(path);
        assertEquals(KakaoRouteClient.MAX_POINTS, t.size());
        assertEquals(0, t.get(0)[0]);
        assertEquals(1000, t.get(t.size() - 1)[0]);
    }
}
