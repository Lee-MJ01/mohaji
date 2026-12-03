package com.ssafy.bu0305.model.service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;

import com.ssafy.bu0305.config.EnjoyTripProperties;
import com.ssafy.bu0305.config.RouteProperties;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.exception.ExternalApiException;
import com.ssafy.bu0305.external.KakaoRouteClient;
import com.ssafy.bu0305.external.TagoClient;
import com.ssafy.bu0305.model.dto.RouteDtos.Point;
import com.ssafy.bu0305.model.dto.TransitDtos.Located;
import com.ssafy.bu0305.model.dto.TransitDtos.Station;
import com.ssafy.bu0305.model.dto.TransitDtos.StationsResponse;
import com.ssafy.bu0305.model.dto.TransitDtos.TimetableResponse;
import com.ssafy.bu0305.model.dto.TransitDtos.TransitOption;
import com.ssafy.bu0305.util.TtlCache;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class TransitServiceImpl implements TransitService {

    static final Set<String> TAGO_MODES = Set.of("TRAIN", "EXPRESS", "INTERCITY", "AIR");
    static final int LIMIT = 30;
    static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    static final String NO_KEY = "지금은 시간표를 볼 수 없어요. 수단과 역 이름만 저장할 수 있어요.";
    static final String PAST_DATE = "지난 날짜라 시간표를 볼 수 없어요.";
    static final String NO_SERVICE = "이 날 운행하는 편이 없어요.";
    /** 고속·시외버스 : 오늘 시간표 기준 (%d/%d = 오늘 월/일) */
    static final String EXPRESS_REFERENCE = "고속버스는 대부분 매일 같은 시각에 다녀서 오늘(%d/%d) 시간표를 기준으로 보여 드려요. 실제 예매 시간표·요금은 이와 다를 수 있어요.";
    static final String INTERCITY_REFERENCE = "시외버스는 당일 배차만 조회돼서 오늘(%d/%d) 시간표를 보여 드려요. 실제 예매 시간표·요금은 이와 다를 수 있어요.";
    static final String EXPRESS_NONE = "오늘 이 구간 고속버스 시간표가 없어요. 수단과 터미널만 저장해 두고 예매할 때 확인해 주세요.";
    static final String INTERCITY_NONE = "오늘 이 구간 시외버스 시간표가 없어요. 수단과 터미널만 저장해 두고 예매할 때 확인해 주세요.";
    /** 날짜와 상관없이 오늘 시간표를 보여 주는 수단 (TAGO 가 먼 날짜 배차를 주지 않는다 : 고속 약 2일 뒤까지, 시외 당일만 — 2026-12-02 실측) */
    static final Set<String> BUS_MODES = Set.of("EXPRESS", "INTERCITY");

    /** 지역 이름(어간) → 가까운 공항 이름에 들어가는 말 (공항이 없는 도시용) */
    static final Map<String, String> AIRPORT_ALIAS = Map.ofEntries(
            Map.entry("서울", "김포"), Map.entry("부산", "김해"), Map.entry("경주", "포항"), Map.entry("서귀포", "제주"),
            Map.entry("강릉", "양양"), Map.entry("속초", "양양"), Map.entry("목포", "무안"), Map.entry("진주", "사천"),
            Map.entry("통영", "사천"), Map.entry("세종", "청주"), Map.entry("대전", "청주"), Map.entry("창원", "김해"));

    private final TagoClient tago;
    private final EnjoyTripProperties props;
    private final KakaoRouteClient kakao;
    private final RouteProperties routeProps;

    /** 역 이름 → 좌표 (역은 움직이지 않는다, 하루 캐시 — 못 찾은 것도 캐시) */
    private final TtlCache<String, Located> locateCache = new TtlCache<>(Duration.ofHours(24), 2000);
    private static final Located NOT_FOUND = new Located(false, null, null, null);

    /** 역·터미널 목록은 거의 바뀌지 않는다 (하루) · 시간표는 10분 */
    private final TtlCache<String, List<Station>> stationCache = new TtlCache<>(Duration.ofHours(24), 64);
    private final TtlCache<String, List<TransitOption>> timetableCache = new TtlCache<>(Duration.ofMinutes(10), 500);

    @Override
    public StationsResponse stations(String mode, Integer sidoCode, String region, String sido, String q) {
        checkMode(mode);
        String key = key();
        if (key == null) {
            return new StationsResponse(List.of(), false);
        }
        String query = q == null ? "" : q.trim();
        if (!query.isEmpty()) {
            List<Station> all = "TRAIN".equals(mode) ? allTrainStations(key) : list(mode, null, key);
            return new StationsResponse(all.stream().filter(s -> s.name() != null && s.name().contains(query))
                    .map(s -> s.withRecommended(recommended(mode, s, region, sido))).limit(LIMIT).toList(), true);
        }
        List<Station> base = list(mode, sidoCode, key);
        String regionStem = stem(region);
        // 추천 안에서는 이름이 지역과 똑같은 곳(부산 → "부산"역) → 지역 이름으로 시작하는 곳 → 나머지 (같으면 원래 순서)
        List<Station> rec = base.stream().filter(s -> recommended(mode, s, region, sido)).map(s -> s.withRecommended(true))
                .sorted(Comparator.comparingInt(s -> rank(s.name(), regionStem))).toList();
        // 열차는 시도 안의 다른 역도 뒤에 붙여 준다 (목록이 짧다). 터미널·공항은 추천만 (나머지는 검색)
        Stream<Station> rest = "TRAIN".equals(mode)
                ? base.stream().filter(s -> rec.stream().noneMatch(r -> r.id().equals(s.id())))
                : Stream.empty();
        return new StationsResponse(Stream.concat(rec.stream(), rest).limit(LIMIT).toList(), true);
    }

    @Override
    public Located locate(String mode, String name, Double nearLat, Double nearLng) {
        checkMode(mode);
        if (name == null || name.isBlank() || name.length() > 50) {
            throw ApiException.badRequest("역 이름을 확인해 주세요.");
        }
        if ("AIR".equals(mode)) { // 공항은 위치가 바뀌지 않는다 : 내장 표 (네트워크·카카오 키 없이도)
            Located a = airport(name);
            if (a != null) {
                return a;
            }
        }
        if (!routeProps.live()) {
            return NOT_FOUND;
        }
        String query = searchQuery(mode, name);
        Point near = nearLat == null || nearLng == null ? null : new Point(nearLat, nearLng);
        String cacheKey = query + "@" + (near == null ? "" : Math.round(near.lat() * 10) + "," + Math.round(near.lng() * 10));
        // 카카오 호출이 잠깐 실패하는 일이 있어 한 번 더 시도한다 (실패는 캐시하지 않는다)
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                return locateCache.get(cacheKey, () -> {
                    // 블록 주변 20km(카카오 반경 상한) 에서 먼저, 없으면 전국에서
                    KakaoRouteClient.Place p = near == null ? null : kakao.keyword(query, near, 20000, routeProps.kakaoKey());
                    if (p == null) {
                        p = kakao.keyword(query, null, 0, routeProps.kakaoKey());
                    }
                    return p == null ? NOT_FOUND : new Located(true, p.name(), p.lat(), p.lng());
                });
            } catch (ExternalApiException e) {
                // 다음 시도, 그래도 실패하면 좌표 없이 (교통편은 저장되고 화면에서 "다시 찾기")
            }
        }
        return NOT_FOUND;
    }

    /**
     * TAGO 국내 공항 15곳 좌표 (2026-12-01 카카오 키워드 검색 결과로 고정). 키 = 이름에서 "국제공항"·"공항" 을 뺀 말
     * "김포국제공항" · "김포" · "김포공항" 모두 김포로 찾는다
     */
    static final Map<String, double[]> AIRPORTS = Map.ofEntries(
            Map.entry("광주", new double[] { 35.13993, 126.81071 }), Map.entry("군산", new double[] { 35.92606, 126.61550 }),
            Map.entry("김포", new double[] { 37.55868, 126.80278 }), Map.entry("김해", new double[] { 35.17249, 128.94679 }),
            Map.entry("대구", new double[] { 35.89984, 128.63784 }), Map.entry("무안", new double[] { 34.99379, 126.38771 }),
            Map.entry("사천", new double[] { 35.09225, 128.08661 }), Map.entry("양양", new double[] { 38.05877, 128.66289 }),
            Map.entry("여수", new double[] { 34.84021, 127.61396 }), Map.entry("울산", new double[] { 35.59285, 129.35590 }),
            Map.entry("원주", new double[] { 37.45921, 127.97712 }), Map.entry("인천", new double[] { 37.44917, 126.45092 }),
            Map.entry("제주", new double[] { 33.50684, 126.49272 }), Map.entry("청주", new double[] { 36.72203, 127.49586 }),
            Map.entry("포항경주", new double[] { 35.98411, 129.43404 }));

    static Located airport(String name) {
        String key = name.replace("국제공항", "").replace("공항", "").replaceAll("[(].*?[)]", "").trim();
        double[] xy = AIRPORTS.get(key);
        if (xy == null && "포항".equals(key)) {
            xy = AIRPORTS.get("포항경주");
        }
        return xy == null ? null : new Located(true, name, xy[0], xy[1]);
    }

    /**
     * TAGO 이름 → 카카오 검색어. 열차 "서울" → "서울역", 고속버스 "서울경부" → "서울경부 고속버스터미널",
     * 시외버스 "경주(역부)" → "경주 시외버스터미널", 항공 "김포국제공항" 그대로
     */
    static String searchQuery(String mode, String name) {
        String n = name.replaceAll("[(].*?[)]", "").trim(); // 괄호 안 설명 빼기
        if (n.isEmpty()) {
            n = name.trim();
        }
        return switch (mode) {
            case "TRAIN" -> n.endsWith("역") ? n : n + "역";
            case "EXPRESS" -> n.contains("터미널") ? n : n + " 고속버스터미널";
            case "INTERCITY" -> n.contains("터미널") ? n : n + " 시외버스터미널";
            default -> n.contains("공항") ? n : n + "공항";
        };
    }

    @Override
    public TimetableResponse timetable(String mode, String from, String to, LocalDate date, String fromName, String toName) {
        checkMode(mode);
        if (!validId(from) || !validId(to)) {
            throw ApiException.badRequest("출발·도착 역을 골라 주세요.");
        }
        if (date == null) {
            throw ApiException.badRequest("날짜를 골라 주세요.");
        }
        String key = key();
        if (key == null) {
            return new TimetableResponse(List.of(), NO_KEY, false);
        }
        LocalDate today = LocalDate.now(SEOUL);
        if (date.isBefore(today)) {
            return new TimetableResponse(List.of(), PAST_DATE, true);
        }
        if (!BUS_MODES.contains(mode)) {
            List<TransitOption> options = fetch(mode, from, to, date, fromName, toName, key);
            return new TimetableResponse(options, options.isEmpty() ? NO_SERVICE : null, true);
        }
        // 고속·시외버스 : 날짜와 상관없이 오늘 시간표를 보여 준다 (그 날짜로 옮겨서).
        // 고속버스는 TAGO 가 며칠 뒤까지만, 시외버스는 당일만 주는 데다 대부분 매일 같은 시각에 다닌다
        boolean intercity = "INTERCITY".equals(mode);
        List<TransitOption> ref = fetch(mode, from, to, today, fromName, toName, key);
        if (ref.isEmpty()) {
            return new TimetableResponse(List.of(), intercity ? INTERCITY_NONE : EXPRESS_NONE, true);
        }
        List<TransitOption> moved = ref.stream().map(o -> onDate(o, today, date)).toList();
        String notice = String.format(intercity ? INTERCITY_REFERENCE : EXPRESS_REFERENCE, today.getMonthValue(), today.getDayOfMonth());
        return new TimetableResponse(moved, notice, true, today);
    }

    private List<TransitOption> fetch(String mode, String from, String to, LocalDate date, String fromName, String toName, String key) {
        // 빈 결과는 캐시하지 않는다 : TAGO 가 잠깐 빈 목록을 주면 10분 동안 "시간표 없음" 으로 굳는 일이 있었다 (2026-12-03)
        return timetableCache.get(mode + ":" + from + ">" + to + "@" + date,
                () -> sorted(tago.timetable(mode, from, to, date, fromName, toName, key)), list -> !list.isEmpty());
    }

    /** 참고 시간표 : 기준일(from) 배차의 시각을 요청한 날짜(to)로 옮긴다 (자정을 넘는 도착은 날짜 차이 그대로) */
    static TransitOption onDate(TransitOption o, LocalDate from, LocalDate to) {
        long shift = java.time.temporal.ChronoUnit.DAYS.between(from, to);
        return new TransitOption(o.mode(), o.carrier(), o.vehicleNo(), o.depName(), o.arrName(),
                o.depTime() == null ? null : o.depTime().plusDays(shift), o.arrTime() == null ? null : o.arrTime().plusDays(shift),
                o.minutes(), o.fare());
    }

    // ------------------------------------------------------------------

    private List<Station> list(String mode, Integer sidoCode, String key) {
        return switch (mode) {
            case "TRAIN" -> {
                String city = sidoCode == null ? null : TagoClient.TRAIN_CITY.get(sidoCode);
                yield city == null ? List.of() : stationCache.get("TRAIN:" + city, () -> tago.trainStations(city, key));
            }
            case "EXPRESS" -> stationCache.get("EXPRESS", () -> tago.expressTerminals(key));
            case "INTERCITY" -> stationCache.get("INTERCITY", () -> tago.intercityTerminals(key));
            default -> stationCache.get("AIR", () -> tago.airports(key));
        };
    }

    private List<Station> allTrainStations(String key) {
        List<Station> all = new ArrayList<>();
        TagoClient.TRAIN_CITY.keySet().stream().sorted().forEach(code -> all.addAll(list("TRAIN", code, key)));
        return all;
    }

    /**
     * 블록 지역에 맞는 곳인지. 열차는 이미 시도로 걸렀으므로 시·군 단위 블록이면 이름에 그 시·군이 들어간 역(신경주 등),
     * 시 단위 블록이면 시도 안 모든 역. 터미널은 이름에 지역이 들어가고(시외버스는 시도도 맞아야), 공항은 이름이나 별칭.
     */
    static boolean recommended(String mode, Station s, String region, String sido) {
        String name = s.name() == null ? "" : s.name();
        String r = stem(region);
        String sd = stem(sido);
        if (r.isEmpty()) {
            return false;
        }
        boolean cityLevel = r.equals(sd) || sd.isEmpty();
        return switch (mode) {
            case "TRAIN" -> cityLevel || name.contains(r);
            case "INTERCITY" -> name.contains(r) && (s.city() == null || sd.isEmpty() || sidoNorm(s.city()).equals(sidoNorm(sido)));
            case "AIR" -> name.contains(r) || (AIRPORT_ALIAS.containsKey(r) && name.contains(AIRPORT_ALIAS.get(r)));
            default -> name.contains(r);
        };
    }

    /** 0 = 이름이 지역과 같음 ("부산"), 1 = 지역으로 시작 ("부산사상"), 2 = 그 밖 ("구포", "신경주") */
    static int rank(String name, String region) {
        if (name == null || region.isEmpty()) {
            return 2;
        }
        String n = name.replace("역", "").replace("터미널", "").trim();
        return n.equals(region) ? 0 : n.startsWith(region) ? 1 : 2;
    }

    /** "경주시" → "경주", "세종특별자치시" → "세종", "서울특별시" → "서울", "경상북도" → "경상북도" (도는 그대로) */
    static String stem(String name) {
        if (name == null) {
            return "";
        }
        String n = name.trim();
        for (String suf : new String[] { "특별자치시", "특별자치도", "특별시", "광역시" }) {
            if (n.endsWith(suf) && n.length() > suf.length()) {
                return n.substring(0, n.length() - suf.length());
            }
        }
        if (n.length() > 2 && (n.endsWith("시") || n.endsWith("군") || n.endsWith("구"))) {
            return n.substring(0, n.length() - 1);
        }
        return n;
    }

    /**
     * 시도 이름을 두 글자로 맞춘다 (TAGO 시외버스 cityName 은 "경상북도"·"경북"·"경산북도"·"전북특별자치도" 가 섞여 온다).
     * 경·전·충 + 북/남 → "경북" 처럼, 나머지는 앞 두 글자 ("서울특별시" → "서울", "강원특별자치도" → "강원")
     */
    static String sidoNorm(String name) {
        if (name == null || name.isBlank()) {
            return "";
        }
        String n = name.trim();
        char first = n.charAt(0);
        if ((first == '경' || first == '전' || first == '충') && n.length() > 1 && !n.startsWith("경기")) {
            int north = n.indexOf('북');
            int south = n.indexOf('남');
            if (north > 0 || south > 0) {
                return first + (north > 0 && (south < 0 || north < south) ? "북" : "남");
            }
        }
        return n.length() >= 2 ? n.substring(0, 2) : n;
    }

    private static List<TransitOption> sorted(List<TransitOption> list) {
        return list.stream().sorted(Comparator.comparing(TransitOption::depTime, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    private static void checkMode(String mode) {
        if (mode == null || !TAGO_MODES.contains(mode)) {
            throw ApiException.badRequest("교통 수단을 확인해 주세요.");
        }
    }

    private static boolean validId(String id) {
        return id != null && id.matches("[A-Za-z0-9]{1,30}");
    }

    private String key() {
        String k = props.api().dataGoKrKey();
        return k == null || k.isBlank() ? null : k;
    }
}
