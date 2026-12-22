package com.ssafy.bu0305.external;

import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

import com.ssafy.bu0305.exception.ExternalApiException;
import com.ssafy.bu0305.model.dto.TransitDtos.Station;
import com.ssafy.bu0305.model.dto.TransitDtos.TransitOption;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 국토교통부 TAGO (공공데이터포털, DATA_GO_KR_KEY). 2026-11 기준 경로 :
 * https://apis.data.go.kr/1613000/{서비스}/{Get…} — 서비스 이름에 Service 접미사가 없고 오퍼레이션은 대문자 Get 으로 시작.
 * <ul>
 * <li>열차 TrainInfo : GetCtyAcctoTrainSttnList(cityCode) · GetStrtpntAlocFndTrainInfo</li>
 * <li>고속버스 ExpBusInfo : GetExpBusTrminlList · GetStrtpntAlocFndExpbusInfo</li>
 * <li>시외버스 SuburbsBusInfo : GetSuberbsBusTrminlList · GetStrtpntAlocFndSuberbsBusInfo (당일 배차만)</li>
 * <li>국내항공 DmstcFlightNvgInfo : GetArprtList · GetFlightOpratInfoList</li>
 * </ul>
 * 응답 필드 이름의 대소문자가 서비스마다 달라(열차는 소문자) 모두 소문자 키로 읽는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TagoClient {

    static final String BASE = "https://apis.data.go.kr/1613000/";
    /** 열차 도시코드 (TAGO GetCtyCodeList) — 우리 시도코드(sidos.sido_code) → TAGO citycode */
    public static final Map<Integer, String> TRAIN_CITY = Map.ofEntries(
            Map.entry(1, "11"), Map.entry(8, "12"), Map.entry(6, "21"), Map.entry(4, "22"), Map.entry(2, "23"),
            Map.entry(5, "24"), Map.entry(3, "25"), Map.entry(7, "26"), Map.entry(31, "31"), Map.entry(32, "32"),
            Map.entry(33, "33"), Map.entry(34, "34"), Map.entry(37, "35"), Map.entry(38, "36"), Map.entry(35, "37"),
            Map.entry(36, "38"));
    private static final DateTimeFormatter YMD = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final RestClient restClient;

    // ------------------------------------------------------------------ 역·터미널·공항

    /** 열차역 (시도 하나, 이미 시도로 거른 목록이라 city 는 비운다) */
    public List<Station> trainStations(String cityCode, String key) {
        return items(call("TrainInfo/GetCtyAcctoTrainSttnList", key, Map.of("cityCode", cityCode), 500), key).stream()
                .map(m -> new Station(s(m, "nodeid"), s(m, "nodename"), null, false)).toList();
    }

    public List<Station> expressTerminals(String key) {
        return items(call("ExpBusInfo/GetExpBusTrminlList", key, Map.of(), 1000), key).stream()
                .map(m -> new Station(s(m, "terminalid"), s(m, "terminalnm"), null, false)).toList();
    }

    public List<Station> intercityTerminals(String key) {
        return items(call("SuburbsBusInfo/GetSuberbsBusTrminlList", key, Map.of(), 3000), key).stream()
                .map(m -> new Station(s(m, "terminalid"), s(m, "terminalnm"), s(m, "cityname"), false)).toList();
    }

    public List<Station> airports(String key) {
        return items(call("DmstcFlightNvgInfo/GetArprtList", key, Map.of(), 100), key).stream()
                .map(m -> new Station(s(m, "airportid"), s(m, "airportnm"), null, false)).toList();
    }

    // ------------------------------------------------------------------ 시간표

    /** 출발·도착지 기준 그날 운행편. fromName·toName 은 응답에 이름이 없을 때(시외버스) 쓴다 */
    public List<TransitOption> timetable(String mode, String from, String to, LocalDate date, String fromName, String toName,
            String key) {
        Map<String, String> q = new HashMap<>();
        String path;
        switch (mode) {
            case "TRAIN" -> {
                path = "TrainInfo/GetStrtpntAlocFndTrainInfo";
                q.put("depPlaceId", from);
                q.put("arrPlaceId", to);
                q.put("depPlandTime", YMD.format(date));
            }
            case "EXPRESS" -> {
                path = "ExpBusInfo/GetStrtpntAlocFndExpbusInfo";
                q.put("depTerminalId", from);
                q.put("arrTerminalId", to);
                q.put("depPlandTime", YMD.format(date));
            }
            case "INTERCITY" -> { // 당일만 제공 (날짜를 받지 않는다)
                path = "SuburbsBusInfo/GetStrtpntAlocFndSuberbsBusInfo";
                q.put("depTerminalId", from);
                q.put("arrTerminalId", to);
            }
            case "AIR" -> {
                path = "DmstcFlightNvgInfo/GetFlightOpratInfoList";
                q.put("depAirportId", from);
                q.put("arrAirportId", to);
                q.put("depPlandTime", YMD.format(date));
            }
            default -> throw new IllegalArgumentException(mode);
        }
        List<TransitOption> out = new ArrayList<>();
        for (Map<String, Object> m : items(call(path, key, q, 300), key)) {
            out.add(toOption(mode, m, fromName, toName));
        }
        return out;
    }

    /** 수단별 필드를 TransitOption 하나로 (테스트용 package 공개) */
    static TransitOption toOption(String mode, Map<String, Object> m, String fromName, String toName) {
        LocalDateTime dep = time(m.get("depplandtime"));
        LocalDateTime arr = time(m.get("arrplandtime"));
        Integer minutes = dep != null && arr != null ? (int) Duration.between(dep, arr).toMinutes() : null;
        return switch (mode) {
            case "TRAIN" -> new TransitOption(mode, s(m, "traingradename"), s(m, "trainno"),
                    or(s(m, "depplacename"), fromName), or(s(m, "arrplacename"), toName), dep, arr, minutes, money(m.get("adultcharge")));
            case "AIR" -> new TransitOption(mode, s(m, "airlinenm"), s(m, "vihicleid"),
                    or(s(m, "depairportnm"), fromName), or(s(m, "arrairportnm"), toName), dep, arr, minutes, money(m.get("economycharge")));
            default -> new TransitOption(mode, s(m, "gradenm"), null,
                    or(s(m, "depplacenm"), fromName), or(s(m, "arrplacenm"), toName), dep, arr, minutes, money(m.get("charge")));
        };
    }

    // ------------------------------------------------------------------ 공통

    private Map<String, Object> call(String path, String key, Map<String, String> query, int rows) {
        UriComponentsBuilder b = UriComponentsBuilder.fromUriString(BASE + path)
                .queryParam("serviceKey", key).queryParam("_type", "json")
                .queryParam("numOfRows", rows).queryParam("pageNo", 1);
        query.forEach(b::queryParam);
        URI uri = b.build(true).toUri(); // 키를 다시 인코딩하지 않는다 (EvChargerClient 와 같은 이유)
        try {
            return restClient.get().uri(uri).retrieve().body(new ParameterizedTypeReference<Map<String, Object>>() { });
        } catch (RestClientException e) {
            throw new ExternalApiException("교통편 정보를 잠시 불러올 수 없어요.", e);
        }
    }

    /**
     * response.body.items.item (배열 또는 한 건이면 객체, 없으면 "" ) → 소문자 키 Map 목록.
     * resultCode 가 00 이 아니면 예외.
     */
    static List<Map<String, Object>> items(Map<String, Object> res) {
        return items(res, null);
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> items(Map<String, Object> res, String key) {
        Map<?, ?> response = res != null && res.get("response") instanceof Map<?, ?> r ? r : Map.of();
        Map<?, ?> header = response.get("header") instanceof Map<?, ?> h ? h : Map.of();
        Object code = header.get("resultCode");
        if (code != null && !"00".equals(String.valueOf(code))) {
            log.warn("TAGO 응답 오류: {}", safeResultMessage(header.get("resultMsg"), key));
            throw new ExternalApiException("교통편 정보를 불러오지 못했어요.");
        }
        Object items = response.get("body") instanceof Map<?, ?> body ? body.get("items") : null;
        Object item = items instanceof Map<?, ?> im ? im.get("item") : null;
        List<Object> raw = item instanceof List<?> l ? (List<Object>) l : item instanceof Map<?, ?> one ? List.of(one) : List.of();
        List<Map<String, Object>> out = new ArrayList<>();
        for (Object o : raw) {
            if (o instanceof Map<?, ?> m) {
                Map<String, Object> lower = new HashMap<>();
                m.forEach((k, v) -> lower.put(String.valueOf(k).toLowerCase(Locale.ROOT), v));
                out.add(lower);
            }
        }
        return out;
    }

    static String safeResultMessage(Object message, String key) {
        String safe = String.valueOf(message);
        if (key != null && !key.isBlank()) {
            safe = redactKey(safe, key);
            try {
                // URLDecoder 가 키의 리터럴 + 문자를 공백으로 바꾸지 않게 한다
                String decoded = URLDecoder.decode(key.replace("+", "%2B"), StandardCharsets.UTF_8);
                safe = redactKey(redactKey(safe, decoded), URLEncoder.encode(decoded, StandardCharsets.UTF_8));
            } catch (IllegalArgumentException ignored) {
                // 인코딩되지 않은 값은 이미 가렸다
            }
        }
        safe = safe.replaceAll("(?i)(?:https?://|https?%3a%2f%2f)[^\\s]+", "[URL]")
                .replaceAll("(?i)((?:service[_-]?key|api[_-]?key|access[_-]?token)[\\s\"']*[=:][\\s\"']*)[^&\\s\"']+", "$1[가림]")
                .replaceAll("[\\p{Cntrl}]", " ");
        return safe.substring(0, Math.min(safe.length(), 300));
    }

    private static String redactKey(String message, String key) {
        return Pattern.compile(Pattern.quote(key), Pattern.CASE_INSENSITIVE).matcher(message).replaceAll("[가림]");
    }

    /**
     * 202612010720 / "20261201051300" → LocalDateTime.
     * 고속버스는 자정 도착을 "202612032400" 처럼 24시로 주기도 한다 → 다음 날 00:00 (예전에는 여기서 예외가 나 시간표 전체가 실패했다).
     * 그 밖의 범위 밖 값(25시·61분·없는 날짜)은 그 편 시각만 비운다
     */
    static LocalDateTime time(Object v) {
        if (v == null) {
            return null;
        }
        String t = v instanceof Number n ? String.valueOf(n.longValue()) : String.valueOf(v).trim();
        if (!t.matches("\\d{12}(\\d{2})?")) {
            return null;
        }
        int hour = Integer.parseInt(t.substring(8, 10));
        int minute = Integer.parseInt(t.substring(10, 12));
        if (hour > 24 || minute > 59 || (hour == 24 && minute > 0)) {
            return null;
        }
        try {
            LocalDateTime day = java.time.LocalDate.of(Integer.parseInt(t.substring(0, 4)), Integer.parseInt(t.substring(4, 6)),
                    Integer.parseInt(t.substring(6, 8))).atStartOfDay();
            return day.plusHours(hour).plusMinutes(minute);
        } catch (java.time.DateTimeException e) {
            return null;
        }
    }

    private static Integer money(Object v) {
        if (v == null) {
            return null;
        }
        try {
            int n = v instanceof Number num ? num.intValue() : Integer.parseInt(String.valueOf(v).trim());
            return n > 0 ? n : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String s(Map<String, Object> m, String k) {
        Object v = m.get(k);
        return v == null ? null : String.valueOf(v).trim();
    }

    private static String or(String a, String b) {
        return a == null || a.isBlank() ? b : a;
    }
}
