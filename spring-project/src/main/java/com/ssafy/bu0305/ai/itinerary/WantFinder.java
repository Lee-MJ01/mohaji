package com.ssafy.bu0305.ai.itinerary;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.ssafy.bu0305.ai.itinerary.CandidatePool.Candidate;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.mapper.AttractionMapper;
import com.ssafy.bu0305.util.GeoUtil;

/**
 * 이름이 아니라 종류로 부탁한 곳("애월 카페", "저녁 먹을 데", "야경 볼 곳")에 맞는 장소를 찾는다.
 * 읍면동 이름은 장소 이름과 주소(addr1)로 맞추고, 주소에도 없으면 그 이름의 장소 근처에서 찾는다.
 */
final class WantFinder {

    /**
     * time 은 어울리는 시각(없으면 null), hits 는 맞는 곳 전부, unchecked 는 자료로 확인하지 못한 낱말("조용한"),
     * anyMeal 은 여행 지역 말고는 특징 없이 "경주 저녁 먹을 데"처럼 말한 식사
     */
    record Found(String want, String time, List<Candidate> hits, List<String> unchecked, boolean anyMeal) {

        Found at(String when) {
            return new Found(want, when, hits, unchecked, anyMeal);
        }

        Found without(java.util.Collection<Integer> nos) {
            return new Found(want, time, hits.stream().filter(c -> !nos.contains(c.attractionNo())).toList(), unchecked, anyMeal);
        }

        boolean has(int attractionNo) {
            return hits.stream().anyMatch(c -> c.attractionNo() == attractionNo);
        }
    }

    private enum Kind { CAFE, NIGHT, STAY, FOOD, SIGHT, OTHER }

    private static final int RESTAURANT = 39;
    private static final int LODGING = 32;
    private static final int ALL = 5000;
    private static final double AROUND_KM = 5.0;
    private static final Set<Integer> SIGHTS = Set.of(12, 14, 28, 38);
    static final List<String> CAFE_WORDS = List.of("카페", "커피", "베이커리", "빵", "디저트", "빙수", "케이크", "찻집", "다방",
            "로스터", "cafe", "coffee", "bakery");
    private static final List<String> NIGHT_WORDS = List.of("전망대", "타워", "스카이", "대교", "야시장", "수변공원", "케이블카", "달맞이");
    private static final Pattern CAFE = Pattern.compile("카페|커피|디저트|빵|베이커리|빙수|케이크|찻집");
    private static final Pattern NIGHT = Pattern.compile("야경|밤\\s?산책|야간");
    private static final Pattern STAY = Pattern.compile("숙소|숙박|호텔|펜션|리조트|게스트하우스|잘\\s?(?:곳|데)|묵을");
    private static final Pattern FOOD = Pattern.compile("먹|맛집|식당|음식|식사|밥|브런치|간식|막창|곱창|고기|갈비|국수|냉면|해장국|[가-힣]집(?:\\s|$)");
    private static final Pattern SIGHT = Pattern.compile("볼\\s?거리|놀\\s?거리|관광지|명소|(?:볼|갈|놀|구경할)\\s?(?:만한\\s?)?(?:곳|데)");
    private static final Pattern MEAL_TIME = Pattern.compile("저녁|점심|아침");
    /** 종류·군더더기 말은 떼고 남은 낱말만 지역·특징으로 본다 */
    private static final Pattern FILLER = Pattern.compile("^(?:카페|커피|디저트|빵집?|베이커리|찻집|야경|야간|밤|산책|숙소|숙박|호텔|펜션|리조트|게스트하우스|잘|묵을"
            + "|먹을|먹거리|먹을거리|맛집|식당|음식점|식사|밥집?|저녁|점심|아침|간식|하나|한|한곳|한군데|두|두곳|곳|데|거|것|볼|갈|들를|만한|만한곳|있는|좋은|맛있는|예쁜|괜찮은"
            + "|유명한|볼거리|놀거리|관광지|명소|볼만한|갈만한|구경할|근처|주변|쪽|좀|더|추가|같은|수|장소|분위기|가볼|보이는|먹는|첫날|마지막날|\\d+일차|(?:첫|둘|셋|넷)째|날)$");
    private static final Pattern JOSA = Pattern.compile("(?<=.{2})(?:에서|에|의|은|는|(?<!마)을|를|이|가|쪽|근처|주변|할|하는|하기)$");

    private static final Pattern ADD = Pattern.compile("넣|추가|들르|들러|들렀|가고\\s?싶");
    private static final Pattern IN_NOTE = Pattern.compile("(?:[가-힣]{2,6}(?:에|에서|의|쪽)?\\s*(?:근처|주변|쪽)?(?:에|에서|의)?\\s*)?"
            + "(?:카페|커피숍|빵집|디저트|맛집|식당|(?:(?:저녁|점심|아침)(?:에|으로)?\\s*)?먹을\\s?(?:데|곳)|저녁|점심|야경|숙소|호텔)");

    private final AttractionMapper mapper;

    WantFinder(AttractionMapper mapper) {
        this.mapper = mapper;
    }

    Found find(String want, RegionScope region, List<String> avoid) {
        Kind kind = kindOf(want);
        // "대구 막창집"의 "대구"는 여행 지역이라 특징이 아니다 (이름에 대구가 든 성당을 부탁한 곳으로 보지 않게)
        List<String> terms = terms(want).stream().filter(t -> region.name() == null || !region.name().contains(t)).toList();
        List<Candidate> rows = rows(kind, terms, region).stream()
                .filter(a -> region.covers(a.getSiGunGuCode())).filter(CandidateCollector::hasPosition)
                .map(CandidateCollector::toCandidate).filter(c -> !FoodAvoid.blocks(avoid, c)).toList();
        List<String> unchecked = new ArrayList<>();
        if (kind == Kind.NIGHT && rows.stream().noneMatch(c -> c.name().contains("야경"))
                && rows.stream().anyMatch(c -> NIGHT_WORDS.stream().anyMatch(c.name()::contains))) {
            unchecked.add("야경");
        }
        if (kind == Kind.OTHER && terms.size() > 1) {
            List<Candidate> all = rows.stream().filter(c -> terms.stream().map(DraftWarnings::key)
                    .allMatch(t -> DraftWarnings.key(c.name()).contains(t) || DraftWarnings.key(c.addr()).contains(t))).toList();
            rows = all.isEmpty() ? rows : all;
        }
        if (kind != Kind.OTHER) {
            for (String term : terms) {
                List<Candidate> matched = matching(rows, term, region);
                if (matched == null && want.contains(term + "집")) {
                    rows = List.of(); // 음식 종류를 말했는데 그런 식당이 자료에 없다
                } else if (matched == null) {
                    unchecked.add(term);
                } else {
                    rows = matched;
                }
            }
        }
        return new Found(want, timeOf(want, kind), rows, unchecked, kind == Kind.FOOD && terms.isEmpty());
    }

    /** 이름이나 주소에 낱말이 있는 곳 → 없으면 그 이름의 장소 5km 안 → 그런 장소도 없으면 지역 이름이 아닌 것으로 보고 null */
    private List<Candidate> matching(List<Candidate> rows, String term, RegionScope region) {
        String key = DraftWarnings.key(term);
        List<Candidate> named = rows.stream().filter(c -> DraftWarnings.key(c.name()).contains(key)
                || DraftWarnings.key(c.addr()).contains(key)).toList();
        if (!named.isEmpty()) {
            return named;
        }
        List<Attraction> place = mapper.selectByTitleKeyword(region.sidoCode(), term, 1);
        if (!place.isEmpty()) {
            Candidate center = CandidateCollector.toCandidate(place.getFirst());
            return rows.stream().filter(c -> km(center, c) <= AROUND_KM)
                    .sorted(Comparator.comparingDouble(c -> km(center, c))).toList();
        }
        return term.matches(".+(?:읍|면|동|리)") ? List.of() : null;
    }

    private List<Attraction> rows(Kind kind, List<String> terms, RegionScope region) {
        int sido = region.sidoCode();
        Integer gugun = region.gugunCode();
        return switch (kind) {
            case CAFE -> mapper.selectByWords(sido, gugun, RESTAURANT, CAFE_WORDS, ALL).stream()
                    .filter(a -> ItineraryRoutePlanner.isDessertOrCafe(a.getTitle())
                            || a.getTitle().contains("로스터")).toList();
            case NIGHT -> nightViews(sido, gugun);
            case STAY -> mapper.selectPopularCandidates(sido, gugun, List.of(LODGING), ALL, 1);
            case FOOD -> mapper.selectPopularCandidates(sido, gugun, List.of(RESTAURANT), ALL, 1).stream()
                    .filter(a -> !ItineraryRoutePlanner.isDessertOrCafe(a.getTitle())).toList();
            case SIGHT -> mapper.selectPopularCandidates(sido, gugun, List.copyOf(SIGHTS), ALL, 1);
            case OTHER -> terms.isEmpty() ? List.of()
                    : mapper.selectByWords(sido, gugun, null, terms, 200).stream().filter(a -> a.getContentTypeId() != null
                            && (a.getContentTypeId() == RESTAURANT || SIGHTS.contains(a.getContentTypeId()))).toList();
        };
    }

    /** 설명에 야경이 적힌 곳. 설명이 빈 지역이 많아, 없으면 이름으로 보아 야경을 볼 만한 곳을 찾는다 */
    private List<Attraction> nightViews(int sido, Integer gugun) {
        List<Attraction> told = sights(mapper.selectByWords(sido, gugun, null, List.of("야경"), 300));
        return !told.isEmpty() ? told : sights(mapper.selectByWords(sido, gugun, null, NIGHT_WORDS, 300)).stream()
                .filter(a -> NIGHT_WORDS.stream().anyMatch(a.getTitle()::contains)).toList();
    }

    private static List<Attraction> sights(List<Attraction> rows) {
        return rows.stream().filter(a -> a.getContentTypeId() != null && SIGHTS.contains(a.getContentTypeId())).toList();
    }

    private static Kind kindOf(String want) {
        if (CAFE.matcher(want).find()) {
            return Kind.CAFE;
        }
        if (NIGHT.matcher(want).find()) {
            return Kind.NIGHT;
        }
        if (STAY.matcher(want).find()) {
            return Kind.STAY;
        }
        return FOOD.matcher(want).find() || (MEAL_TIME.matcher(want).find() && terms(want).isEmpty()) ? Kind.FOOD
                : SIGHT.matcher(want).find() ? Kind.SIGHT : Kind.OTHER;
    }

    /** 고칠 내용 문장에서 종류로 부탁한 곳을 찾는다 ("거기에 애월 카페 하나 넣어 줘" → "애월 카페"). 없으면 null */
    static String fromNote(String note) {
        Matcher add = ADD.matcher(note == null ? "" : note);
        if (!add.find()) {
            return null;
        }
        Matcher m = IN_NOTE.matcher(note.substring(0, add.start()));
        String last = null;
        while (m.find()) {
            last = m.group().strip();
        }
        return last;
    }

    static List<String> terms(String want) {
        List<String> out = new ArrayList<>();
        for (String raw : want.replaceAll("[\"'()\\[\\],.!?]", " ").trim().split("\\s+")) {
            String word = FILLER.matcher(raw).matches() ? "" : JOSA.matcher(raw).replaceAll("");
            // "애월카페"처럼 붙여 쓴 말은 종류를 떼어 낸다
            word = word.replaceAll("(?<=.{2})(?:카페|맛집|식당|호텔|펜션|숙소|집)$", "");
            if (word.length() >= 2 && !FILLER.matcher(word).matches()) {
                out.add(word);
            }
        }
        return out;
    }

    private static String timeOf(String want, Kind kind) {
        if (want.contains("아침") || want.contains("브런치")) {
            return "09:00";
        }
        if (want.contains("점심")) {
            return "12:00";
        }
        if (kind == Kind.NIGHT) {
            return "19:30";
        }
        if (want.contains("저녁")) {
            return "18:00";
        }
        return kind == Kind.CAFE || want.contains("간식") ? "15:00" : kind == Kind.STAY ? "20:30" : null;
    }

    /** 식당을 시각 없이 부탁했는지 : 점심이 비었으면 점심, 아니면 저녁에 넣는다 */
    static boolean isPlainMeal(Found found) {
        return found.time() == null && kindOf(found.want()) == Kind.FOOD;
    }

    private static double km(Candidate a, Candidate b) {
        return GeoUtil.km(a.lat(), a.lng(), b.lat(), b.lng());
    }
}
