package com.ssafy.bu0305.ai.tool;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Future;

import org.springframework.stereotype.Component;

import com.ssafy.bu0305.model.dto.TransitDtos.Located;
import com.ssafy.bu0305.model.dto.TransitDtos.RoutePair;
import com.ssafy.bu0305.model.dto.TransitDtos.RoutesResponse;
import com.ssafy.bu0305.model.dto.TransitDtos.Station;
import com.ssafy.bu0305.model.dto.TransitDtos.StationsResponse;
import com.ssafy.bu0305.model.dto.TransitDtos.TimetableResponse;
import com.ssafy.bu0305.model.dto.TransitDtos.TransitOption;
import com.ssafy.bu0305.model.service.TransitService;
import com.ssafy.bu0305.util.GeoUtil;

import lombok.RequiredArgsConstructor;

/**
 * 도시 사이 열차·고속/시외버스·비행기 시간표 조회 공용 (RouteTool·CityTransit).
 * 역·터미널·공항 고르기 규칙과 병렬 대기를 한곳에 둔다.
 */
@Component
@RequiredArgsConstructor
public class IntercityRides {

    /** 큰 도시에서 장거리 열차가 서는 역 (시도코드 → TAGO 역 이름 앞부분). 없는 시도는 도시 이름이 들어간 역 */
    static final Map<Integer, List<String>> RAIL_HUBS = Map.of(1, List.of("서울", "용산", "청량리"),
            3, List.of("대전", "서대전"), 4, List.of("동대구", "서대구"), 5, List.of("광주송정"), 6, List.of("부산", "부전"),
            7, List.of("울산", "태화강"));
    /** 제주를 오가는 육지 공항 */
    static final List<String> AIRPORTS = List.of("김포", "김해", "대구", "광주", "청주", "여수", "울산", "원주", "군산", "사천",
            "포항", "무안", "양양");
    static final int NEAR_AIRPORTS = 3;
    static final String JEJU = "제주";

    /** 조회 출발·도착 지점. stationHint 가 있으면("서울역") 그 역만 본다 */
    public record Endpoint(Integer sidoCode, String city, String sidoName, double lat, double lng, String stationHint) {
        public Endpoint(Integer sidoCode, String city, String sidoName, double lat, double lng) {
            this(sidoCode, city, sidoName, lat, lng, null);
        }
    }

    /** 시간표 한 편 + 역·터미널·공항 ID + 참고 시간표 여부 */
    public record Run(String mode, String depId, String arrId, TransitOption option, boolean reference) {
    }

    private final TransitService transitService;

    /** 열차 편을 역 쌍별로 모아 돌려준다. 일부 실패했는데 편이 하나도 없으면 예외 */
    public List<List<Run>> trainRunGroups(Endpoint from, Endpoint to, LocalDate date, long enough, long lastCall) {
        Future<List<Station>> fromF = Parallel.start(() -> trainStations(from));
        List<Station> tos = trainStations(to);
        List<Station> froms = Parallel.await(fromF, lastCall);
        if (froms == null) {
            throw new IllegalStateException("역 목록을 받지 못했어요");
        }
        // 두 도시의 큰 역이 끼는 편부터 묻고, 하나도 없을 때만 나머지 역끼리 (시간표 한 번에 2~3초)
        List<Future<List<Run>>> main = new ArrayList<>();
        for (int i = 0; i < froms.size(); i++) {
            for (int j = 0; j < tos.size(); j++) {
                if (i == 0 || j == 0) {
                    Station f = froms.get(i);
                    Station t = tos.get(j);
                    main.add(Parallel.start(() -> timetableRuns("TRAIN", f, t, date)));
                }
            }
        }
        List<List<Run>> found = collectGroups("열차", main, enough, lastCall);
        if (!found.isEmpty() || froms.size() < 2 || tos.size() < 2) {
            return found;
        }
        List<Future<List<Run>>> rest = new ArrayList<>();
        for (Station f : froms.subList(1, froms.size())) {
            for (Station t : tos.subList(1, tos.size())) {
                rest.add(Parallel.start(() -> timetableRuns("TRAIN", f, t, date)));
            }
        }
        return collectGroups("열차", rest, enough, lastCall);
    }

    /** 열차 편 전체 목록 (모든 역 쌍 합침) */
    public List<Run> trainRuns(Endpoint from, Endpoint to, LocalDate date, long enough, long lastCall) {
        return trainRunGroups(from, to, date, enough, lastCall).stream().flatMap(List::stream).toList();
    }

    /** 역 이름을 말했으면 그 역, 아니면 그 도시에서 장거리 열차가 서는 역 */
    List<Station> trainStations(Endpoint s) {
        if (s.sidoCode() == null) {
            return List.of();
        }
        StationsResponse res = transitService.stations("TRAIN", s.sidoCode(), s.city(), s.sidoName(), null);
        if (!res.live()) {
            throw new IllegalStateException("역 목록을 받지 못했어요");
        }
        List<Station> all = res.stations();
        if (s.stationHint() != null && !s.stationHint().isBlank()) {
            List<Station> same = all.stream().filter(x -> s.stationHint().equals(x.name() + "역")).toList();
            if (!same.isEmpty()) {
                return same;
            }
        }
        List<String> hubs = RAIL_HUBS.get(s.sidoCode());
        if (hubs == null) {
            return all.stream().filter(Station::recommended).limit(2).toList();
        }
        return hubs.stream().flatMap(h -> all.stream().filter(x -> x.name().startsWith(h)).limit(1)).toList();
    }

    /** 고속버스, 없으면 시외버스 (둘 다 찾으면 호출이 많아 느리다) */
    public List<Run> busRuns(Endpoint from, Endpoint to, LocalDate date) {
        List<Run> express = null;
        try {
            express = busRuns("EXPRESS", from, to, date);
        } catch (RuntimeException e) {
            // 시외버스라도 찾아본다
        }
        if (express != null && !express.isEmpty()) {
            return express;
        }
        List<Run> intercity = busRuns("INTERCITY", from, to, date);
        if (intercity.isEmpty() && express == null) {
            throw new IllegalStateException("고속버스 시간표를 받지 못했어요");
        }
        return intercity;
    }

    /** 지정한 버스 종류(EXPRESS | INTERCITY) 시간표 */
    public List<Run> busRuns(String mode, Endpoint from, Endpoint to, LocalDate date) {
        if (from.sidoCode() == null || to.sidoCode() == null) {
            return List.of();
        }
        RoutesResponse res = transitService.routes(mode, from.sidoCode(), from.city(), from.sidoName(),
                to.sidoCode(), to.city(), to.sidoName());
        if (!res.live()) {
            throw new IllegalStateException("터미널 목록을 받지 못했어요");
        }
        if (res.pairs().isEmpty()) {
            return List.of();
        }
        RoutePair p = res.pairs().getFirst(); // 편이 가장 많은 터미널
        TimetableResponse tt = transitService.timetable(mode, p.fromId(), p.toId(), date, p.fromName(), p.toName());
        return toRuns(mode, p.fromId(), p.toId(), tt);
    }

    /** 육지 쪽에서 가까운 공항 3곳 가운데 제주 편이 있는 가장 가까운 곳의 편 목록 */
    public List<Run> flightRuns(Endpoint land, boolean toJeju, LocalDate date, long lastCall) {
        Station jeju = airport(JEJU);
        if (jeju == null) {
            throw new IllegalStateException("공항 목록을 받지 못했어요");
        }
        record Near(String name, double km) {
        }
        List<Station> near = AIRPORTS.stream().map(a -> {
            Located l = transitService.locate("AIR", a, null, null);
            double km = l.found() ? GeoUtil.km(l.lat(), l.lng(), land.lat(), land.lng()) : Double.MAX_VALUE;
            return new Near(a, km);
        }).sorted(Comparator.comparingDouble(Near::km)).limit(NEAR_AIRPORTS)
                .map(n -> airport(n.name())).filter(Objects::nonNull).toList();
        List<Future<List<Run>>> waiting = near.stream()
                .map(a -> Parallel.start(() -> toJeju ? timetableRuns("AIR", a, jeju, date)
                        : timetableRuns("AIR", jeju, a, date)))
                .toList();
        boolean failed = false;
        for (Future<List<Run>> f : waiting) { // 가까운 공항부터
            List<Run> list = Parallel.await(f, lastCall);
            if (list != null && hasTimed(list)) {
                return list;
            }
            failed |= list == null;
        }
        if (failed) {
            throw new IllegalStateException("비행기 시간표를 받지 못했어요");
        }
        return List.of();
    }

    private Station airport(String name) {
        return transitService.stations("AIR", null, null, null, name).stations().stream().findFirst().orElse(null);
    }

    private List<Run> timetableRuns(String mode, Station from, Station to, LocalDate date) {
        TimetableResponse tt = transitService.timetable(mode, from.id(), to.id(), date, from.name(), to.name());
        return toRuns(mode, from.id(), to.id(), tt);
    }

    private static List<Run> toRuns(String mode, String fromId, String toId, TimetableResponse tt) {
        if (tt == null || tt.options() == null || tt.options().isEmpty()) {
            return List.of();
        }
        boolean ref = tt.referenceDate() != null;
        return tt.options().stream().map(o -> new Run(mode, fromId, toId, o, ref)).toList();
    }

    private static boolean hasTimed(List<Run> list) {
        return list.stream().anyMatch(r -> r.option() != null && r.option().minutes() != null && r.option().minutes() > 0);
    }

    /** enough 까지 모아 보고, 편이 하나도 없는데 받지 못한 조회가 있으면 lastCall 까지 더 기다린다 */
    private static List<List<Run>> collectGroups(String label, List<Future<List<Run>>> waiting, long enough, long lastCall) {
        for (long until : new long[] { enough, lastCall }) {
            List<List<Run>> groups = new ArrayList<>();
            boolean missed = false;
            for (Future<List<Run>> f : waiting) {
                List<Run> list = Parallel.await(f, until);
                missed |= list == null;
                if (list != null && hasTimed(list)) {
                    groups.add(list);
                }
            }
            if (!groups.isEmpty() || !missed) {
                return groups;
            }
        }
        throw new IllegalStateException(label + " 시간표를 받지 못했어요");
    }
}
