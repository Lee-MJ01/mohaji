package com.ssafy.bu0305.ai.tool;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Future;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.resource.dto.TravelTimeInfo;
import com.ssafy.bu0305.ai.resource.dto.TravelTimeInfo.Ride;
import com.ssafy.bu0305.ai.resource.dto.TravelTimeInfo.Route;
import com.ssafy.bu0305.ai.tool.PlaceFinder.Found;
import com.ssafy.bu0305.ai.tool.PlaceFinder.Spot;
import com.ssafy.bu0305.model.dto.RouteDtos.OptionsRequest;
import com.ssafy.bu0305.model.dto.RouteDtos.Point;
import com.ssafy.bu0305.model.dto.RouteDtos.RouteOption;
import com.ssafy.bu0305.model.dto.RouteDtos.RouteStep;
import com.ssafy.bu0305.model.dto.TransitDtos.Located;
import com.ssafy.bu0305.model.dto.TransitDtos.RoutePair;
import com.ssafy.bu0305.model.dto.TransitDtos.RoutesResponse;
import com.ssafy.bu0305.model.dto.TransitDtos.Station;
import com.ssafy.bu0305.model.dto.TransitDtos.StationsResponse;
import com.ssafy.bu0305.model.dto.TransitDtos.TransitOption;
import com.ssafy.bu0305.model.service.RouteService;
import com.ssafy.bu0305.model.service.TransitService;

import lombok.RequiredArgsConstructor;

/** 이동 시간 Tool : 카카오 길찾기(자동차·대중교통·도보)와 TAGO 시간표(도시 사이 열차·버스·비행기) */
@Component
@RequiredArgsConstructor
public class RouteTool {

    /** 장소 찾기와 전체 조회의 시간 제한 */
    private static final long PLACE_LIMIT_MS = 4500;
    private static final long TOTAL_LIMIT_MS = 9500;
    /** 열차 시간을 하나라도 받았으면 다른 역과 버스는 이때까지만 기다린다 (첫 조회는 하나에 2~4초 걸린다) */
    private static final long ENOUGH_LIMIT_MS = 6000;
    /** 안쪽 조회는 전체 기한보다 먼저 끝나야 한다 (같거나 늦으면 이미 받은 편까지 버려진다) */
    private static final long LAST_CALL_MS = TOTAL_LIMIT_MS - 500;
    /** 이보다 멀면 도시 사이로 보고 열차·버스 시간표도 찾는다 (직선 km, 서울–수원이 약 30km) */
    static final double INTERCITY_KM = 25;
    /** 수단을 말하지 않아도 걷는 시간을 함께 주는 거리 (직선 km) */
    static final double WALK_KM = 1.5;
    /** 겹치는 이름을 상대 지점 가까운 곳으로 정할 수 있는 거리 (직선 km) */
    private static final double NEAR_KM = 50;

    static final String LIVE = "카카오 길찾기 실제 값";
    static final String ESTIMATED = "직선거리로 어림한 값 (실제 길찾기 값이 아님)";

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("M월 d일");
    private static final DateTimeFormatter DAY_TIME = DateTimeFormatter.ofPattern("M월 d일 HH:mm");

    /** 다리가 없어 배로만 가는 곳 (주소 기준) */
    private static final Pattern ISLAND = Pattern.compile("울릉군|우도면|추자면|(가파|마라)[리로]|옹진군 (백령|대청|연평|덕적|자월)면|신안군 흑산면"
            + "|통영시 (욕지|한산|사량)면|여수시 삼산면|완도군 (노화읍|금일읍|보길면|소안면|청산면|생일면)");
    private static final String JEJU = "제주";
    private static final String MAINLAND = "육지";
    /** 이 위도보다 남쪽은 제주도 (추자도는 ISLAND 로 먼저 가른다) */
    private static final double JEJU_LAT = 33.7;

    /** 큰 도시에서 장거리 열차가 서는 역 (시도코드 → TAGO 역 이름의 앞부분). 없는 시도는 도시 이름이 들어간 역 */
    private static final Map<Integer, List<String>> RAIL_HUBS = Map.of(1, List.of("서울", "용산", "청량리"),
            3, List.of("대전", "서대전"), 4, List.of("동대구", "서대구"), 5, List.of("광주송정"), 6, List.of("부산", "부전"),
            7, List.of("울산", "태화강"));
    /** 제주를 오가는 육지 공항 */
    private static final List<String> AIRPORTS = List.of("김포", "김해", "대구", "광주", "청주", "여수", "울산", "원주", "군산", "사천",
            "포항", "무안", "양양");
    private static final int NEAR_AIRPORTS = 3;

    private final PlaceFinder places;
    private final RouteService routeService;
    private final TransitService transitService;

    @Tool(name = "getTravelTime", description = "두 곳 사이의 이동 시간·거리·통행료·택시비·대중교통 요금과 가는 방법을 실제 길찾기와 열차·버스·비행기 시간표로 조회한다. "
            + "\"강릉에서 속초까지 차로 얼마나 걸려\", \"서울역에서 경복궁 어떻게 가\", \"서울에서 부산 KTX 얼마나 걸려\"처럼 이동을 물으면 상식으로 답하지 말고 반드시 쓴다. "
            + "지금 출발 기준이다. 답할 때 from·to(실제 기준 지점)와 notes 를 밝히고, estimated 가 true 인 값은 어림값이라고 말한다. "
            + "rides 는 실제로 타고 내리는 역·터미널(from, to)도 함께 말한다. candidates 가 있으면 이름이 겹친 것이다 : 앞 대화로 분명하면 그 후보 이름으로 다시 조회하고, 아니면 어느 곳인지 묻는다.")
    public TravelTimeInfo getTravelTime(
            @ToolParam(description = "출발지 이름. 사용자가 말한 그대로 쓴다. 도시만 말했으면 도시 이름만 쓰고 역 이름으로 바꾸지 않는다(\"서울에서\" → 서울. 서울역으로 쓰면 용산역 열차가 빠진다). 도시, 역·공항, 관광지. 겹칠 수 있는 이름은 지역을 붙인다. 예: 강릉, 서울역, 제주공항, 강원 고성군, 경주 불국사. 출발지를 모르면 지어내지 말고 먼저 묻는다") String origin,
            @ToolParam(description = "도착지 이름. 쓰는 법은 출발지와 같다") String destination,
            @ToolParam(description = "이동수단: CAR(자동차·택시), TRANSIT(대중교통 전체), TRAIN(KTX·열차만), BUS(버스만), WALK(걷기). 말하지 않았으면 비운다(자동차와 대중교통을 함께 조회)", required = false) String mode,
            ToolContext ctx) {
        AiToolSupport.step(ctx, "이동 시간을 알아보는 중이에요");
        return AiToolSupport.trace(ctx).record("getTravelTime",
                AiToolSupport.args("origin", origin, "destination", destination, "mode", mode),
                () -> travel(origin, destination, mode(mode)),
                RouteTool::summary,
                e -> TravelTimeInfo.none(List.of("지금은 이동 시간을 조회하지 못했어요."), List.of()));
    }

    private TravelTimeInfo travel(String origin, String destination, String mode) {
        long placeLimit = Parallel.deadline(PLACE_LIMIT_MS);
        long enough = Parallel.deadline(ENOUGH_LIMIT_MS);
        long lastCall = Parallel.deadline(LAST_CALL_MS);
        long limit = Parallel.deadline(TOTAL_LIMIT_MS);
        Future<Found> fromF = Parallel.start(() -> places.find(origin));
        Future<Found> toF = Parallel.start(() -> places.find(destination));
        Found foundFrom = orUnavailable(Parallel.await(fromF, placeLimit));
        Found foundTo = orUnavailable(Parallel.await(toF, placeLimit));
        foundFrom = settle(foundFrom, foundTo.spot());
        foundTo = settle(foundTo, foundFrom.spot());
        if (foundFrom.spot() == null || foundTo.spot() == null) {
            return TravelTimeInfo.none(
                    Stream.of(foundFrom, foundTo).map(Found::message).filter(Objects::nonNull).distinct().toList(),
                    Stream.of(foundFrom, foundTo).flatMap(f -> f.candidates().stream()).distinct().toList());
        }
        Spot from = foundFrom.spot();
        Spot to = foundTo.spot();
        double km = from.km(to);
        List<String> notes = new ArrayList<>();
        Stream.of(from, to).map(Spot::note).filter(Objects::nonNull).distinct().forEach(notes::add);
        if (km < 0.05) {
            notes.add("출발지와 도착지가 같은 곳(" + from.label() + ")으로 잡혔어요.");
            return TravelTimeInfo.none(notes, List.of());
        }
        if (!zone(from).equals(zone(to))) {
            return overSea(from, to, notes, limit, lastCall);
        }

        boolean trainOnly = "TRAIN".equals(mode);
        boolean busOnly = "BUS".equals(mode);
        List<String> modes = trainOnly || busOnly ? List.of("TRANSIT") : mode != null ? List.of(mode)
                : km <= WALK_KM ? List.of("CAR", "TRANSIT", "WALK") : List.of("CAR", "TRANSIT");
        boolean intercity = modes.contains("TRANSIT") && km >= INTERCITY_KM && !JEJU.equals(zone(from));
        List<Future<RouteOption>> routesF = modes.stream().map(m -> Parallel.start(() -> route(from, to, m))).toList();
        Future<Ride> trainF = intercity && !busOnly ? Parallel.start(() -> train(from, to, enough, lastCall)) : null;
        Future<Ride> busF = intercity && !trainOnly ? Parallel.start(() -> bus(from, to)) : null;

        List<Route> routes = new ArrayList<>();
        for (int i = 0; i < modes.size(); i++) {
            RouteOption o = Parallel.await(routesF.get(i), limit);
            if (o != null && !(intercity && o.estimated() && "TRANSIT".equals(o.mode()))) { // 도시 사이 대중교통 어림값은 너무 달라 버린다
                routes.add(toRoute(o));
            } else if (o == null) {
                notes.add(label(modes.get(i)) + " 길찾기 결과를 받지 못했어요.");
            }
        }
        List<Ride> rides = new ArrayList<>();
        Ride train = trainF == null ? NO_RIDE : Parallel.await(trainF, limit);
        if (train != null && train != NO_RIDE) {
            rides.add(train);
        }
        Ride bus = busF == null ? NO_RIDE : Parallel.await(busF, rides.isEmpty() ? limit : enough);
        if (bus != null && bus != NO_RIDE) {
            rides.add(bus);
        }
        if (routes.stream().anyMatch(r -> !r.estimated())) {
            notes.add(LocalDateTime.now(SEOUL).format(DAY_TIME) + "에 조회한 교통 상황 기준이에요. 출발 시각에 따라 달라져요.");
        }
        if (routes.stream().anyMatch(Route::estimated)) {
            notes.add("실제 길찾기 값을 받지 못한 구간은 직선거리로 어림한 시간이에요. 섬처럼 배를 타야 하는 곳이면 이 시간과 거리는 틀린 값이니 말하지 말고, 배편을 확인하라고 안내해요.");
        }
        if (!rides.isEmpty()) {
            notes.add("열차·버스 시간은 오늘(" + LocalDate.now(SEOUL).format(DAY) + ") 시간표 기준이고, 역·터미널까지 오가는 시간은 빠졌어요.");
        }
        if (trainF != null && (train == null || train == NO_RIDE)) {
            notes.add(train == null ? "열차 시간표는 지금 받지 못했어요. 열차가 없다는 뜻은 아니에요." : "오늘 바로 가는 열차는 찾지 못했어요.");
        }
        if (busF != null && (bus == null || bus == NO_RIDE)) {
            notes.add(bus == null ? "고속·시외버스 시간표는 아직 받지 못했어요. 버스가 없다는 뜻은 아니에요."
                    : "고속·시외버스 시간표는 찾지 못했어요. 시외버스는 일부 지역만 조회돼서 실제로는 있을 수 있고, 시내버스를 갈아타는 것보다 빠를 수 있으니 버스터미널에서 확인해 보는 게 좋아요.");
        }
        return new TravelTimeInfo(!routes.isEmpty() || !rides.isEmpty(), from.label(), to.label(), routes, rides, notes, List.of());
    }

    private static Found orUnavailable(Found f) {
        return f == null ? Found.missing(PlaceFinder.UNAVAILABLE) : f;
    }

    /** 이름이 겹쳐도 검색 첫 결과만 상대 지점 가까이에 있으면 그곳으로 본다 ("경주역 → 불국사"). 고른 곳은 note 로 밝힌다 */
    private static Found settle(Found f, Spot other) {
        if (other == null || f.options().size() < 2) {
            return f;
        }
        Spot first = f.options().getFirst();
        if (first.km(other) > NEAR_KM || f.options().stream().skip(1).anyMatch(o -> o.km(other) <= NEAR_KM)) {
            return f;
        }
        return Found.of(first.noted(false, "같은 이름이 여러 곳이라 가까운 " + first.fullName() + " 기준으로 봤어요."));
    }

    // ------------------------------------------------------------------ 길찾기

    /** 카카오 추천 경로 (대중교통은 가장 빠른 경로). 잠깐의 실패면 한 번 더, 그래도 없으면 estimated=true 인 어림값 */
    private RouteOption route(Spot from, Spot to, String mode) {
        OptionsRequest req = new OptionsRequest(new Point(from.lat(), from.lng()), new Point(to.lat(), to.lng()), mode);
        RouteOption o = routeService.options(req).options().getFirst();
        return o.estimated() ? routeService.options(req).options().getFirst() : o;
    }

    private static Route toRoute(RouteOption o) {
        boolean transit = "TRANSIT".equals(o.mode());
        return new Route(label(o.mode()), o.estimated(), o.estimated() ? ESTIMATED : LIVE, o.minutes(), time(o.minutes()),
                Math.round(o.meters() / 100.0) / 10.0, "CAR".equals(o.mode()) ? o.fare() : null, o.taxiFare(),
                transit ? o.fare() : null, o.transfers(), transit ? o.walkMinutes() : null,
                o.steps().stream().map(RouteTool::step).toList());
    }

    /** "지하철 2호선 : 강남역 → 잠실역 (12분, 7정거장)", 걷기는 "걷기 5분", 갈아타기는 "갈아타기 2분", 자동차는 "동해고속도로 48.2km" */
    private static String step(RouteStep s) {
        if ("ROAD".equals(s.type())) {
            return s.name() + " " + Math.round(s.meters() / 100.0) / 10.0 + "km";
        }
        if (s.from() == null) {
            return "걷기 " + s.minutes() + "분";
        }
        if (!"SUBWAY".equals(s.type()) && !"BUS".equals(s.type())) {
            return "갈아타기 " + s.minutes() + "분" + (s.from().equals(s.to()) ? "" : " : " + s.from() + " → " + s.to());
        }
        String kind = "SUBWAY".equals(s.type()) ? "지하철" : "버스";
        return kind + (s.name() == null ? "" : " " + s.name()) + " : " + s.from() + " → " + s.to() + " (" + s.minutes() + "분"
                + (s.stops() == null ? "" : ", " + s.stops() + "정거장") + ")";
    }

    // ------------------------------------------------------------------ 도시 사이 열차·버스

    /** 조회는 됐지만 편이 없음 (실패는 null) */
    private static final Ride NO_RIDE = new Ride(null, null, null, null, 0, null, null, null, 0);

    private Ride train(Spot from, Spot to, long enough, long lastCall) {
        Future<List<Station>> fromF = Parallel.start(() -> trainStations(from));
        List<Station> tos = trainStations(to);
        List<Station> froms = Parallel.await(fromF, lastCall);
        if (froms == null) {
            throw new IllegalStateException("역 목록을 받지 못했어요");
        }
        // 두 도시의 큰 역이 끼는 편부터 묻고, 하나도 없을 때만 나머지 역끼리 (시간표 한 번에 2~3초)
        List<Future<List<TransitOption>>> main = new ArrayList<>();
        for (int i = 0; i < froms.size(); i++) {
            for (int j = 0; j < tos.size(); j++) {
                if (i == 0 || j == 0) {
                    main.add(timetableLater(froms.get(i), tos.get(j)));
                }
            }
        }
        Ride r = fastest("열차", main, enough, lastCall);
        if (r != NO_RIDE || froms.size() < 2 || tos.size() < 2) {
            return r;
        }
        List<Future<List<TransitOption>>> rest = new ArrayList<>();
        for (Station f : froms.subList(1, froms.size())) {
            for (Station t : tos.subList(1, tos.size())) {
                rest.add(timetableLater(f, t));
            }
        }
        return fastest("열차", rest, enough, lastCall);
    }

    private Future<List<TransitOption>> timetableLater(Station from, Station to) {
        return Parallel.start(() -> timetable("TRAIN", from, to));
    }

    /** 역 이름을 말했으면 그 역, 아니면 그 도시에서 장거리 열차가 서는 역 */
    private List<Station> trainStations(Spot s) {
        if (s.sidoCode() == null) {
            return List.of();
        }
        StationsResponse res = transitService.stations("TRAIN", s.sidoCode(), city(s), s.region1(), null);
        if (!res.live()) {
            throw new IllegalStateException("역 목록을 받지 못했어요");
        }
        List<Station> all = res.stations();
        if (!s.area()) {
            String said = s.name().split(" ")[0];
            List<Station> same = all.stream().filter(x -> said.equals(x.name() + "역")).toList();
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
    private Ride bus(Spot from, Spot to) {
        Ride express = null;
        try {
            express = bus("EXPRESS", "고속버스", from, to);
        } catch (RuntimeException e) {
            // 시외버스라도 찾아본다
        }
        if (express != null && express != NO_RIDE) {
            return express;
        }
        Ride intercity = bus("INTERCITY", "시외버스", from, to);
        if (intercity == NO_RIDE && express == null) {
            throw new IllegalStateException("고속버스 시간표를 받지 못했어요");
        }
        return intercity;
    }

    private Ride bus(String mode, String label, Spot from, Spot to) {
        if (from.sidoCode() == null || to.sidoCode() == null) {
            return NO_RIDE;
        }
        RoutesResponse res = transitService.routes(mode, from.sidoCode(), city(from), from.region1(), to.sidoCode(), city(to),
                to.region1());
        if (!res.live()) {
            throw new IllegalStateException("터미널 목록을 받지 못했어요");
        }
        if (res.pairs().isEmpty()) {
            return NO_RIDE;
        }
        RoutePair p = res.pairs().getFirst(); // 편이 가장 많은 터미널
        return ride(label, transitService.timetable(mode, p.fromId(), p.toId(), LocalDate.now(SEOUL), p.fromName(), p.toName()).options());
    }

    private List<TransitOption> timetable(String mode, Station from, Station to) {
        return transitService.timetable(mode, from.id(), to.id(), LocalDate.now(SEOUL), from.name(), to.name()).options();
    }

    /**
     * 여러 역 가운데 가장 빠른 편이 있는 곳. enough 까지 모두 모아 보고, 편이 하나도 없을 때만 늦는 역을 lastCall 까지 더 기다린다.
     * 편이 없는데 받지 못한 시간표가 있으면 예외 (편 없음과 구분)
     */
    private static Ride fastest(String label, List<Future<List<TransitOption>>> waiting, long enough, long lastCall) {
        Ride best = NO_RIDE;
        for (long until : new long[] { enough, lastCall }) {
            boolean missed = false;
            for (Future<List<TransitOption>> f : waiting) {
                List<TransitOption> list = Parallel.await(f, until);
                Ride r = list == null ? NO_RIDE : ride(label, list);
                missed |= list == null;
                if (r != NO_RIDE && (best == NO_RIDE || r.fastestMinutes() < best.fastestMinutes())) {
                    best = r;
                }
            }
            if (best != NO_RIDE || !missed) {
                return best;
            }
        }
        throw new IllegalStateException(label + " 시간표를 받지 못했어요");
    }

    /** 대표 편 : 심야를 뺀 가장 빠른 편 가운데 가장 흔한 등급 */
    private static Ride ride(String label, List<TransitOption> list) {
        List<TransitOption> timed = list.stream().filter(o -> o.minutes() != null && o.minutes() > 0)
                .sorted(Comparator.comparingInt(TransitOption::minutes)).toList();
        if (timed.isEmpty()) {
            return NO_RIDE;
        }
        List<TransitOption> day = timed.stream().filter(o -> !grade(o).contains("심야")).toList();
        if (day.isEmpty()) {
            day = timed;
        }
        int fastest = day.getFirst().minutes();
        Map<String, List<TransitOption>> grades = day.stream().filter(o -> o.minutes() == fastest)
                .collect(Collectors.groupingBy(RouteTool::grade, LinkedHashMap::new, Collectors.toList()));
        TransitOption best = grades.values().stream().max(Comparator.comparingInt(List::size)).orElseThrow().getFirst();
        return new Ride(label, best.depName(), best.arrName(), grade(best), fastest, time(fastest),
                time(day.get(day.size() / 2).minutes()), best.fare(), timed.size());
    }

    /** "KTX-산천(B-type)" → "KTX-산천" */
    private static String grade(TransitOption o) {
        return o.carrier() == null ? "" : o.carrier().replaceAll("[(].*?[)]", "").strip();
    }

    /** TAGO 추천에 쓰는 도시 이름 : 특별·광역시는 시도, 도는 시·군 ("수원시 팔달구" → "수원시") */
    private static String city(Spot s) {
        return s.sidoCode() <= 8 || s.region2() == null ? s.region1() : s.region2().split(" ")[0];
    }

    // ------------------------------------------------------------------ 바다를 건너는 구간

    /** 카카오 자동차 경로에는 배 시간이 섞일 수 있어 묻지 않는다. 제주는 비행기 시간표, 다른 섬은 모른다고 한다 */
    private TravelTimeInfo overSea(Spot from, Spot to, List<String> notes, long limit, long lastCall) {
        boolean toJeju = JEJU.equals(zone(to));
        if (!(toJeju && MAINLAND.equals(zone(from)) || JEJU.equals(zone(from)) && MAINLAND.equals(zone(to)))) {
            notes.add("배를 타야 하는 섬이라 이동 시간을 계산하지 못해요. 배 시간표는 여객선 예매처에서 확인해야 해요.");
            return new TravelTimeInfo(false, from.label(), to.label(), List.of(), List.of(), notes, List.of());
        }
        notes.add("제주는 바다를 건너야 해서 자동차나 걸어서만은 갈 수 없어요. 배편은 조회하지 못해요.");
        Ride flight = Parallel.await(Parallel.start(() -> flight(toJeju ? from : to, toJeju, lastCall)), limit);
        if (flight == null) {
            notes.add("비행기 시간표를 받지 못했어요.");
        } else if (flight == NO_RIDE) {
            notes.add("가까운 공항에서 오늘 제주를 오가는 비행기를 찾지 못했어요.");
        } else {
            notes.add("비행기 시간은 오늘(" + LocalDate.now(SEOUL).format(DAY) + ") 시간표 기준이고, 공항까지 오가는 시간과 탑승 수속 시간은 빠졌어요.");
        }
        List<Ride> rides = flight == null || flight == NO_RIDE ? List.of() : List.of(flight);
        return new TravelTimeInfo(!rides.isEmpty(), from.label(), to.label(), List.of(), rides, notes, List.of());
    }

    /** 육지 쪽에서 가까운 공항 3곳 가운데 제주 편이 있는 가장 가까운 곳 */
    private Ride flight(Spot land, boolean toJeju, long lastCall) {
        Station jeju = airport(JEJU);
        if (jeju == null) {
            throw new IllegalStateException("공항 목록을 받지 못했어요");
        }
        record Near(String name, double km) {
        }
        List<Station> near = AIRPORTS.stream().map(a -> {
            Located l = transitService.locate("AIR", a, null, null);
            return new Near(a, l.found() ? new Spot(a, l.lat(), l.lng(), null, null, null, null, false, null).km(land) : Double.MAX_VALUE);
        }).sorted(Comparator.comparingDouble(Near::km)).limit(NEAR_AIRPORTS).map(n -> airport(n.name())).filter(Objects::nonNull).toList();
        List<Future<List<TransitOption>>> waiting = near.stream()
                .map(a -> Parallel.start(() -> toJeju ? timetable("AIR", a, jeju) : timetable("AIR", jeju, a))).toList();
        boolean failed = false;
        for (Future<List<TransitOption>> f : waiting) { // 가까운 공항부터
            List<TransitOption> list = Parallel.await(f, lastCall);
            Ride r = list == null ? NO_RIDE : ride("비행기", list);
            if (r != NO_RIDE) {
                return r;
            }
            failed |= list == null;
        }
        if (failed) {
            throw new IllegalStateException("비행기 시간표를 받지 못했어요");
        }
        return NO_RIDE;
    }

    private Station airport(String name) {
        return transitService.stations("AIR", null, null, null, name).stations().stream().findFirst().orElse(null);
    }

    /** 육지 / 제주 / 배로만 가는 섬 이름. 서로 다르면 바다를 건너야 한다 */
    static String zone(Spot s) {
        Matcher m = ISLAND.matcher(s.addr() == null ? "" : s.addr());
        return m.find() ? m.group() : s.lat() < JEJU_LAT ? JEJU : MAINLAND;
    }

    // ------------------------------------------------------------------

    /** LLM 이 준 값을 CAR·TRANSIT·TRAIN·BUS·WALK 로. 모르는 말이면 null (자동차와 대중교통) */
    static String mode(String mode) {
        String m = mode == null ? "" : mode.strip().toUpperCase(Locale.ROOT);
        if (m.matches("CAR|자동차|차|승용차|렌터카|운전|택시|TAXI")) {
            return "CAR";
        }
        if (m.matches("TRANSIT|대중교통|지하철|비행기")) {
            return "TRANSIT";
        }
        if (m.matches("TRAIN|기차|열차|KTX|SRT")) {
            return "TRAIN";
        }
        if (m.matches("BUS|버스|고속버스|시외버스")) {
            return "BUS";
        }
        return m.matches("WALK|도보|걷기|걸어서") ? "WALK" : null;
    }

    private static String label(String mode) {
        return switch (mode) {
            case "CAR" -> "자동차";
            case "WALK" -> "걷기";
            default -> "대중교통";
        };
    }

    /** 59 → "59분", 135 → "2시간 15분" */
    static String time(int minutes) {
        return minutes < 60 ? minutes + "분" : minutes / 60 + "시간" + (minutes % 60 == 0 ? "" : " " + minutes % 60 + "분");
    }

    private static String summary(TravelTimeInfo r) {
        if (!r.found()) {
            return r.notes().isEmpty() ? "찾지 못했어요" : r.notes().getLast();
        }
        List<String> parts = new ArrayList<>();
        r.routes().forEach(x -> parts.add(x.mode() + " " + x.time() + (x.estimated() ? "(어림)" : "")));
        r.rides().forEach(x -> parts.add(x.mode() + " " + x.fastest()));
        return r.from() + " → " + r.to() + " : " + String.join(", ", parts);
    }
}
