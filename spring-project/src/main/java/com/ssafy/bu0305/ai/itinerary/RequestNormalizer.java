package com.ssafy.bu0305.ai.itinerary;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.itinerary.NormalizeResult.Ok;
import com.ssafy.bu0305.ai.itinerary.NormalizeResult.Rejected;
import com.ssafy.bu0305.model.dto.Gugun;
import com.ssafy.bu0305.model.dto.Sido;
import com.ssafy.bu0305.model.mapper.RegionMapper;

/** 일정 요청의 지역 범위·날짜·기본값을 정리한다. */
@Component
public class RequestNormalizer {

    static final String UNDATED_ASSUMPTION = "날짜는 아직 정하지 않았어요 (저장할 때 고를 수 있어요)";
    static final int MAX_DAYS = 10;
    static final int MAX_AHEAD_DAYS = 365;
    static final int MAX_PLACES = 5;
    private static final Set<String> METRO = Set.of("서울", "부산", "대구", "인천", "광주", "대전", "울산", "세종");
    private static final java.util.Map<String, String> SIDO_ALIAS = java.util.Map.of("경남", "경상남도", "경북", "경상북도",
            "충남", "충청남도", "충북", "충청북도", "전남", "전라남도", "전북", "전북특별자치도", "전라북도", "전북특별자치도",
            "강원도", "강원특별자치도");
    private static final Pattern PEOPLE_IN_TEXT = Pattern.compile("(\\d{1,2})\\s*(?:명|인)");
    private static final Pattern ALONE = Pattern.compile("혼자|홀로|솔로|혼행|혼여");
    private static final Pattern GROUP = Pattern.compile("친구들|가족|일행|단체|모임|동료|부모님|아이들|여럿|여러|동기|동아리|셋이");
    private static final Pattern REGION_SPLIT = Pattern.compile("[\\s,/&·]+");
    private static final Pattern MULTI_SPLIT = Pattern.compile("(?:->|[\\s,/&·→]+)");
    /** "서울에서 출발해 부산" 처럼 출발지(집)만 앞에 붙은 말은 뗀다 */
    private static final Pattern DEPARTURE_PREFIX = Pattern
            .compile("^[가-힣]{2,10}(?:에서)?\\s*출발(?:해|해서|하여|하는|하고)?\\s+");
    private static final Pattern ISO = Pattern.compile("(\\d{4})\\s*[-./]\\s*(\\d{1,2})\\s*[-./]\\s*(\\d{1,2})");
    private static final Pattern MD = Pattern.compile("(\\d{1,2})\\s*(?:/|월)\\s*(\\d{1,2})\\s*일?");

    private final RegionMapper regionMapper;
    private final Clock clock;

    public RequestNormalizer(RegionMapper regionMapper, Clock clock) {
        this.regionMapper = regionMapper;
        this.clock = clock;
    }

    public NormalizeResult normalize(ItineraryRequest r) {
        List<String> assumptions = new ArrayList<>();
        List<Sido> sidos = regionMapper.selectSidos();
        List<String> rawDayRegions = r.dayRegions() == null ? List.of()
                : r.dayRegions().stream().filter(s -> !isBlank(s)).map(String::trim).toList();
        boolean explicitDayRegions = !rawDayRegions.isEmpty();
        List<RegionScope> cities = null;
        RegionScope scope = null;

        if (explicitDayRegions) {
            List<RegionScope> resolved = new ArrayList<>(rawDayRegions.size());
            for (String entry : rawDayRegions) {
                RegionScope one = resolveCityEntry(entry, sidos);
                if (one == null) {
                    return new Rejected("'" + entry + "' 지역을 찾지 못했어요. 서울, 부산 해운대구처럼 지역 이름을 알려주세요.");
                }
                resolved.add(one);
            }
            if (distinctSidoCount(resolved) >= 2) {
                cities = resolved;
            } else {
                scope = mergeSameSido(resolved, sidos);
            }
        } else {
            String cleanedRegion = stripDeparture(r.region());
            MultiParse parsed = parseMultiCity(cleanedRegion, sidos);
            if (parsed.distinctSidos() >= 2) {
                cities = parsed.cities();
            } else {
                scope = resolveRegion(cleanedRegion, assumptions);
                if (scope == null && parsed.allMatched() && parsed.cities().size() == 1) {
                    scope = parsed.cities().getFirst();
                }
            }
        }

        if (cities == null && scope == null) {
            return new Rejected("어느 지역인지 못 찾았어요. 서울, 부산 해운대구처럼 지역 이름을 알려주세요.");
        }

        LocalDate today = LocalDate.now(clock);
        boolean undated = isBlank(r.startDate());
        boolean hasEnd = !undated && !isBlank(r.endDate());
        Integer nights = r.nights();
        if (!hasEnd && nights != null && (nights < 0 || nights >= MAX_DAYS)) {
            return new Rejected("일정은 최대 10일까지 만들 수 있어요. 기간을 줄여서 알려주세요.");
        }
        LocalDate start = undated ? today.plusDays(30) : parse(r.startDate(), today);
        if (start == null) {
            return new Rejected("날짜를 알아듣지 못했어요. 12/20 또는 2026-12-20처럼 알려주세요.");
        }
        if (undated) {
            assumptions.add(UNDATED_ASSUMPTION);
        }

        LocalDate end;
        List<RegionScope> dayRegions = List.of();
        if (cities != null) {
            boolean periodSpecified = hasEnd || nights != null;
            int requestedDays;
            if (hasEnd) {
                end = parse(r.endDate(), start);
                if (end == null) {
                    return new Rejected("끝나는 날짜를 알아듣지 못했어요. 12/22 또는 2026-12-22처럼 알려주세요.");
                }
                if (end.isBefore(start)) {
                    return new Rejected("끝나는 날짜가 시작일보다 빨라요. 날짜를 다시 알려주세요.");
                }
                requestedDays = (int) ChronoUnit.DAYS.between(start, end) + 1;
            } else if (nights != null) {
                requestedDays = nights + 1;
            } else {
                requestedDays = cities.size();
            }

            int dayCount;
            if (explicitDayRegions) {
                if (cities.size() < requestedDays) {
                    dayRegions = padLast(cities, requestedDays);
                    dayCount = requestedDays;
                } else {
                    // dayRegions 길이가 일수보다 길면 기간을 말하지 않은 것으로 보고 목록 길이를 따른다
                    dayRegions = List.copyOf(cities);
                    dayCount = cities.size();
                }
            } else if (periodSpecified) {
                if (requestedDays < cities.size()) {
                    return new Rejected("도시 " + cities.size() + "곳을 돌려면 " + cities.size()
                            + "일은 필요해요. 기간을 늘리거나 도시를 줄여서 알려주세요.");
                }
                dayRegions = distributeDays(cities, requestedDays);
                dayCount = requestedDays;
            } else {
                dayRegions = List.copyOf(cities);
                dayCount = cities.size();
            }
            if (dayCount > MAX_DAYS) {
                return new Rejected("일정은 최대 " + MAX_DAYS + "일까지 만들 수 있어요. 기간을 줄여서 알려주세요.");
            }
            end = start.plusDays(dayCount - 1L);
            scope = dayRegions.getFirst();
        } else {
            if (undated) {
                if (nights == null && explicitDayRegions) {
                    end = start.plusDays(rawDayRegions.size() - 1L);
                } else {
                    end = start.plusDays(nights == null ? 1 : nights);
                    if (nights == null) {
                        assumptions.add("기간을 몰라 1박 2일로 짰어요");
                    }
                }
            } else if (hasEnd) {
                end = parse(r.endDate(), start);
                if (end == null) {
                    return new Rejected("끝나는 날짜를 알아듣지 못했어요. 12/22 또는 2026-12-22처럼 알려주세요.");
                }
            } else if (nights == null && explicitDayRegions) {
                end = start.plusDays(rawDayRegions.size() - 1L);
            } else {
                end = start.plusDays(nights == null ? 0 : nights);
                if (nights == null) {
                    assumptions.add("당일 여행으로 가정했어요");
                }
            }
        }
        if (start.isBefore(today)) {
            return new Rejected("이미 지난 날짜예요. 오늘 이후 날짜로 알려주세요.");
        }
        if (start.isAfter(today.plusDays(MAX_AHEAD_DAYS))) {
            return new Rejected("너무 먼 날짜예요. 오늘부터 1년 안의 날짜로 알려주세요.");
        }
        if (end.isBefore(start)) {
            return new Rejected("끝나는 날짜가 시작일보다 빨라요. 날짜를 다시 알려주세요.");
        }
        if (ChronoUnit.DAYS.between(start, end) + 1 > MAX_DAYS) {
            return new Rejected("일정은 최대 " + MAX_DAYS + "일까지 만들 수 있어요. 기간을 줄여서 알려주세요.");
        }
        int people = r.people() == null ? 0 : r.people();
        int guess = guessPeople(r.companions());
        // "친구들"처럼 여럿이라고 했는데 2명이면 사용자가 말한 숫자가 아니라 어림값이다
        if (people < 1 || (people == 2 && guess > 2 && r.companions().contains("들"))) {
            people = guess;
            assumptions.add(people + "명으로 가정했어요");
        }
        String style = "보통";
        if (!isBlank(r.style())) {
            style = r.style().trim();
        } else {
            assumptions.add("보통 속도로 가정했어요");
        }
        String transport = switch (r.transport() == null ? "" : r.transport().strip()) {
            case "TRANSIT", "대중교통" -> "TRANSIT";
            case "CAR", "자동차" -> "CAR";
            default -> null;
        };
        return new Ok(new NormalizedRequest(scope, start, end, people, r.companions(), style,
                List.copyOf(assumptions), r.baseDraftId(), r.refineNote(), cleanPlaces(r.places()), undated, transport,
                cleanPlaces(r.wants()), cleanAvoid(r.avoid()), dayRegions));
    }

    /** 동행 말로 인원을 어림한다 : 혼자 1명, 친구들·가족처럼 여럿이면 3명, 그 밖에는 2명 */
    static int guessPeople(String companions) {
        if (isBlank(companions)) {
            return 2;
        }
        Matcher m = PEOPLE_IN_TEXT.matcher(companions);
        if (m.find()) {
            // "친구 3명"은 나를 더해 4명, "4인 가족"은 그대로 4명
            return Math.max(1, Integer.parseInt(m.group(1))) + (companions.matches(".*친구\\s*\\d.*") ? 1 : 0);
        }
        if (ALONE.matcher(companions).find()) {
            return 1;
        }
        return GROUP.matcher(companions).find() ? 3 : 2;
    }

    /** 지역 말만 범위로 바꾼다 (못 찾으면 null) */
    RegionScope scope(String region) {
        return resolveCityEntry(stripDeparture(region), regionMapper.selectSidos());
    }

    private record MultiParse(List<RegionScope> cities, boolean allMatched) {
        long distinctSidos() {
            return cities.stream().map(RegionScope::sidoCode).distinct().count();
        }
    }

    private static String stripDeparture(String region) {
        if (isBlank(region)) {
            return region;
        }
        String stripped = DEPARTURE_PREFIX.matcher(region.trim()).replaceFirst("");
        return stripped.isBlank() ? region : stripped;
    }

    private static long distinctSidoCount(List<RegionScope> list) {
        return list.stream().map(RegionScope::sidoCode).distinct().count();
    }

    /** dayRegions 가 일수보다 짧으면 마지막 도시로 채운다 */
    private static List<RegionScope> padLast(List<RegionScope> cities, int days) {
        List<RegionScope> out = new ArrayList<>(days);
        out.addAll(cities);
        RegionScope last = cities.getLast();
        while (out.size() < days) {
            out.add(last);
        }
        return List.copyOf(out);
    }

    /** 도시 수보다 일수가 많으면 앞 도시부터 하루씩 더 준다 (같은 도시는 이어지게) */
    private static List<RegionScope> distributeDays(List<RegionScope> cities, int days) {
        int m = cities.size();
        int base = days / m;
        int rem = days % m;
        List<RegionScope> out = new ArrayList<>(days);
        for (int i = 0; i < m; i++) {
            int count = base + (i < rem ? 1 : 0);
            for (int j = 0; j < count; j++) {
                out.add(cities.get(i));
            }
        }
        return List.copyOf(out);
    }

    /** 한 시도 안의 여러 항목을 기존 단일 범위(구군 여럿이면 multi)로 합친다 */
    private static RegionScope mergeSameSido(List<RegionScope> scopes, List<Sido> sidos) {
        RegionScope first = scopes.getFirst();
        int sidoCode = first.sidoCode();
        String sidoName = sidos == null ? first.name()
                : sidos.stream().filter(s -> s.getSidoCode() == sidoCode).map(Sido::getSidoName).findFirst()
                        .orElse(first.name());
        java.util.Map<Integer, String> guguns = new java.util.LinkedHashMap<>();
        boolean anyWide = false;
        for (RegionScope s : scopes) {
            if (s.gugunCodes().isEmpty()) {
                anyWide = true;
            } else {
                for (int code : s.gugunCodes()) {
                    guguns.putIfAbsent(code, s.gugunName(code));
                }
            }
        }
        RegionScope.Kind wide = isMetro(sidoName) ? RegionScope.Kind.METRO_CITY : RegionScope.Kind.PROVINCE;
        if (guguns.isEmpty() || (anyWide && guguns.size() == 0)) {
            return new RegionScope(sidoCode, null, sidoName, wide);
        }
        if (guguns.size() == 1 && !anyWide) {
            var e = guguns.entrySet().iterator().next();
            return new RegionScope(sidoCode, e.getKey(), sidoName + " " + e.getValue(), RegionScope.Kind.GUGUN);
        }
        if (guguns.size() > 1) {
            String names = String.join(RegionScope.GUGUN_JOIN, guguns.values());
            return new RegionScope(sidoCode, null, sidoName + " " + names, wide, List.copyOf(guguns.keySet()));
        }
        return new RegionScope(sidoCode, null, sidoName, wide);
    }

    /** 도시 하나 해석: 시도 기준 → 전국 유일 구군 이름 */
    private RegionScope resolveCityEntry(String entry, List<Sido> sidos) {
        if (isBlank(entry)) {
            return null;
        }
        RegionScope bySido = resolveRegion(entry, null, sidos);
        if (bySido != null) {
            return bySido;
        }
        return findUniqueGugun(entry.trim(), sidos, null);
    }

    /** "서울, 부산, 서울" / "전북 전주시, 전남 여수시" / "서울 → 부산" / "전주, 여수" 를 도시 목록으로 나눈다 */
    private MultiParse parseMultiCity(String text, List<Sido> sidos) {
        if (isBlank(text)) {
            return new MultiParse(List.of(), false);
        }
        String[] rawTokens = MULTI_SPLIT.split(text.trim());
        List<String> tokens = java.util.Arrays.stream(rawTokens).filter(t -> !t.isEmpty()).toList();
        if (tokens.isEmpty()) {
            return new MultiParse(List.of(), false);
        }
        record Entry(Sido sido, List<Gugun> guguns) {
        }
        List<Entry> entries = new ArrayList<>();
        Sido currentSido = null;
        List<Gugun> currentGuguns = null;
        List<Gugun> allGuguns = null;
        boolean allMatched = true;

        for (String t : tokens) {
            Sido s = findSido(t, sidos);
            if (s != null) {
                List<Gugun> attached = new ArrayList<>();
                // "부산해운대구"처럼 시도 이름 뒤에 구군이 붙은 경우
                String rem = !t.equals(s.getSidoName()) && !SIDO_ALIAS.containsKey(t) && !s.getSidoName().startsWith(t)
                        && t.startsWith(s.getSidoName()) ? t.substring(s.getSidoName().length()) : "";
                if (rem.length() >= 2) {
                    List<Gugun> gs = regionMapper.selectGuguns(s.getSidoCode());
                    if (gs != null) {
                        gs.stream().filter(g -> g.getGugunName().equals(rem) || g.getGugunName().startsWith(rem))
                                .findFirst().ifPresent(attached::add);
                    }
                }
                entries.add(new Entry(s, attached));
                currentSido = s;
                currentGuguns = null;
                continue;
            }
            if (currentSido != null && t.length() >= 2) {
                if (currentGuguns == null) {
                    currentGuguns = regionMapper.selectGuguns(currentSido.getSidoCode());
                }
                Gugun hit = currentGuguns == null ? null
                        : currentGuguns.stream().filter(g -> g.getGugunName().equals(t) || g.getGugunName().startsWith(t))
                                .findFirst().orElse(null);
                if (hit != null) {
                    List<Gugun> list = entries.getLast().guguns();
                    if (list.stream().noneMatch(g -> g.getGugunCode() == hit.getGugunCode())) {
                        list.add(hit);
                    }
                    continue;
                }
            }
            if (t.length() >= 2) {
                if (allGuguns == null) {
                    allGuguns = regionMapper.selectAllGuguns();
                }
                Gugun unique = matchUniqueGugun(t, allGuguns);
                if (unique != null) {
                    Sido owner = sidos == null ? null : sidos.stream()
                            .filter(x -> x.getSidoCode() == unique.getSidoCode()).findFirst().orElse(null);
                    if (owner != null) {
                        List<Gugun> attached = new ArrayList<>();
                        attached.add(unique);
                        entries.add(new Entry(owner, attached));
                        currentSido = owner;
                        currentGuguns = null;
                        continue;
                    }
                }
            }
            allMatched = false;
        }
        List<RegionScope> out = new ArrayList<>(entries.size());
        for (Entry e : entries) {
            Sido s = e.sido();
            RegionScope.Kind wide = isMetro(s.getSidoName()) ? RegionScope.Kind.METRO_CITY : RegionScope.Kind.PROVINCE;
            if (e.guguns().isEmpty()) {
                out.add(new RegionScope(s.getSidoCode(), null, s.getSidoName(), wide));
            } else if (e.guguns().size() == 1) {
                Gugun g = e.guguns().getFirst();
                out.add(new RegionScope(s.getSidoCode(), g.getGugunCode(), s.getSidoName() + " " + g.getGugunName(),
                        RegionScope.Kind.GUGUN));
            } else {
                String names = e.guguns().stream().map(Gugun::getGugunName)
                        .collect(java.util.stream.Collectors.joining(RegionScope.GUGUN_JOIN));
                out.add(new RegionScope(s.getSidoCode(), null, s.getSidoName() + " " + names, wide,
                        e.guguns().stream().map(Gugun::getGugunCode).toList()));
            }
        }
        return new MultiParse(out, allMatched);
    }

    private RegionScope findUniqueGugun(String token, List<Sido> sidos, List<Gugun> cachedAll) {
        if (isBlank(token) || token.length() < 2 || token.contains(" ")) {
            return null;
        }
        List<Gugun> all = cachedAll != null ? cachedAll : regionMapper.selectAllGuguns();
        Gugun g = matchUniqueGugun(token, all);
        if (g == null || sidos == null) {
            return null;
        }
        Sido sido = sidos.stream().filter(s -> s.getSidoCode() == g.getSidoCode()).findFirst().orElse(null);
        return sido == null ? null : new RegionScope(sido.getSidoCode(), g.getGugunCode(),
                sido.getSidoName() + " " + g.getGugunName(), RegionScope.Kind.GUGUN);
    }

    /** 전국 구군 가운데 이름으로 딱 하나만 정해질 때 반환 (겹치면 null) */
    private static Gugun matchUniqueGugun(String token, List<Gugun> allGuguns) {
        if (allGuguns == null || allGuguns.isEmpty() || token.length() < 2) {
            return null;
        }
        List<Gugun> hits = allGuguns.stream()
                .filter(g -> g.getGugunName() != null
                        && (g.getGugunName().equals(token) || stemGugun(g.getGugunName()).equals(token)))
                .toList();
        return hits.size() == 1 ? hits.getFirst() : null;
    }

    private static String stemGugun(String name) {
        return name.length() >= 3 && name.matches(".*[시군구]$") ? name.substring(0, name.length() - 1) : name;
    }

    private static List<String> cleanAvoid(List<String> avoid) {
        return avoid == null ? List.of()
                : avoid.stream().filter(a -> !isBlank(a)).map(String::strip).distinct().limit(MAX_PLACES).toList();
    }

    /** 공백 정리 · 2자 미만 버림 · 띄어쓰기만 다른 중복 제거 · 최대 5개 */
    private static List<String> cleanPlaces(List<String> places) {
        if (places == null) {
            return List.of();
        }
        java.util.Map<String, String> byKey = new java.util.LinkedHashMap<>();
        for (String p : places) {
            if (p == null) {
                continue;
            }
            String name = p.trim();
            if (name.length() < 2) {
                continue;
            }
            byKey.putIfAbsent(name.replaceAll("\\s+", ""), name);
        }
        return byKey.values().stream().limit(MAX_PLACES).toList();
    }

    /** 연도가 없으면 기준일 이후 가장 가까운 날로 본다. 못 읽으면 null */
    private LocalDate parse(String text, LocalDate base) {
        String t = text.trim();
        try {
            Matcher iso = ISO.matcher(t);
            if (iso.find()) {
                return LocalDate.of(Integer.parseInt(iso.group(1)), Integer.parseInt(iso.group(2)),
                        Integer.parseInt(iso.group(3)));
            }
            Matcher md = MD.matcher(t);
            if (md.find()) {
                LocalDate c = LocalDate.of(base.getYear(), Integer.parseInt(md.group(1)),
                        Integer.parseInt(md.group(2)));
                return c.isBefore(base) ? c.plusYears(1) : c;
            }
        } catch (DateTimeException | NumberFormatException e) {
            return null;
        }
        return null;
    }

    private RegionScope resolveRegion(String region, List<String> assumptions) {
        return resolveRegion(region, assumptions, regionMapper.selectSidos());
    }

    private RegionScope resolveRegion(String region, List<String> assumptions, List<Sido> sidos) {
        if (isBlank(region)) {
            return null;
        }
        String text = region.trim();
        String[] tokens = REGION_SPLIT.split(text);
        Sido sido = findSido(tokens[0], sidos);
        if (sido == null) {
            return null;
        }
        int sidoCode = sido.getSidoCode();
        List<String> unknown = new ArrayList<>();
        List<Gugun> found = findGuguns(sido, tokens, unknown);
        if (found.size() == 1) {
            Gugun gugun = found.getFirst();
            if (text.matches(".*[,/&·].*")) {
                noteUnknown(unknown, sido, assumptions);
            }
            return new RegionScope(sidoCode, gugun.getGugunCode(), sido.getSidoName() + " " + gugun.getGugunName(),
                    RegionScope.Kind.GUGUN);
        }
        RegionScope.Kind wide = isMetro(sido.getSidoName()) ? RegionScope.Kind.METRO_CITY : RegionScope.Kind.PROVINCE;
        if (found.size() > 1) {
            noteUnknown(unknown, sido, assumptions);
            String names = found.stream().map(Gugun::getGugunName)
                    .collect(java.util.stream.Collectors.joining(RegionScope.GUGUN_JOIN));
            return new RegionScope(sidoCode, null, sido.getSidoName() + " " + names, wide,
                    found.stream().map(Gugun::getGugunCode).toList());
        }
        if (tokens.length > 1 && assumptions != null) {
            assumptions.add(tokens[tokens.length - 1] + "을(를) 찾지 못해 " + sido.getSidoName() + " 전체로 짰어요");
        }
        return new RegionScope(sidoCode, null, sido.getSidoName(), wide);
    }

    /** 함께 말한 시군구 중 이 시도에 없는 곳은 빼고 짰다고 남긴다 */
    private static void noteUnknown(List<String> unknown, Sido sido, List<String> assumptions) {
        if (assumptions == null) {
            return;
        }
        unknown.stream().filter(t -> t.matches(".{2,}[시군구]"))
                .forEach(t -> assumptions.add(t + "은(는) " + sido.getSidoName() + "에서 찾지 못해 빼고 짰어요"));
    }

    /** 시도 찾기: 이름 그대로 → 별칭(경남 등) → 이름의 앞부분(제주) → 시도 이름으로 시작하는 말(부산해운대구). 모호하면 null */
    private Sido findSido(String token, List<Sido> sidos) {
        if (sidos == null) {
            return null;
        }
        for (Sido s : sidos) {
            if (s.getSidoName().equals(token)) {
                return s;
            }
        }
        String alias = SIDO_ALIAS.get(token);
        if (alias != null) {
            for (Sido s : sidos) {
                if (s.getSidoName().equals(alias)) {
                    return s;
                }
            }
        }
        if (token.length() >= 2) {
            List<Sido> prefixed = sidos.stream().filter(s -> s.getSidoName().startsWith(token)).toList();
            if (prefixed.size() == 1) {
                return prefixed.get(0);
            }
        }
        Sido longest = null;
        for (Sido s : sidos) {
            String n = s.getSidoName();
            if (n.length() >= 2 && token.startsWith(n) && (longest == null || n.length() > longest.getSidoName().length())) {
                longest = s;
            }
        }
        return longest;
    }

    /** 시도 뒤에 붙은 말 중 구군 이름과 같거나(해운대구) 앞부분이 같은(해운대) 것 모두 (말한 순서, 최대 5곳) */
    private List<Gugun> findGuguns(Sido sido, String[] tokens, List<String> unknown) {
        List<Gugun> guguns = regionMapper.selectGuguns(sido.getSidoCode());
        java.util.Map<Integer, Gugun> found = new java.util.LinkedHashMap<>();
        for (int i = 1; guguns != null && i < tokens.length; i++) {
            String t = tokens[i];
            if (t.length() < 2 || t.equals(tokens[0]) || t.equals(sido.getSidoName())) {
                continue;
            }
            Gugun hit = guguns.stream().filter(g -> g.getGugunName().equals(t) || g.getGugunName().startsWith(t))
                    .findFirst().orElse(null);
            if (hit == null) {
                unknown.add(t);
            } else {
                found.putIfAbsent(hit.getGugunCode(), hit);
            }
        }
        return found.values().stream().limit(MAX_PLACES).toList();
    }

    private static boolean isMetro(String sidoName) {
        return sidoName.contains("특별시") || sidoName.contains("광역시")
                || METRO.stream().anyMatch(sidoName::startsWith);
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
