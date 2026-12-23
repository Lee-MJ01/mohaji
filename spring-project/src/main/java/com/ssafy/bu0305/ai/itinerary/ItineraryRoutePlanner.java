package com.ssafy.bu0305.ai.itinerary;

import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.itinerary.CandidatePool.Candidate;
import com.ssafy.bu0305.ai.itinerary.IssueJudge.JudgedIssue;
import com.ssafy.bu0305.model.mapper.AttractionMapper;
import com.ssafy.bu0305.util.GeoUtil;
import com.ssafy.bu0305.util.TravelEstimator;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** 최종 방문 순서에서 가까운 식당을 고르고, 이동과 머무는 시간을 더해 시각을 다시 잡는다. */
@Slf4j
@Component
@RequiredArgsConstructor
class ItineraryRoutePlanner {

    private static final int RESTAURANT = 39;
    private static final int LODGING = 32;
    private static final int NOON = 12 * 60;
    private static final int AFTERNOON_START = 13 * 60;
    private static final int EARLY_DINNER = 17 * 60;
    private static final int DINNER = 18 * 60;
    private static final int LODGING_TIME = 20 * 60 + 30;
    private static final int LONG_GAP_MIN = 90;
    private static final int SNACK_FROM = 13 * 60 + 30;
    private static final int SNACK_TO = 16 * 60 + 30;
    private static final double FOODIE_KEEP_KM = 5.0;
    private static final int FILLER_STAY_MIN = 60;
    private static final double FILLER_MAX_KM = 15.0;
    private static final int DAY_END = 24 * 60;
    private static final List<String> DESSERT_WORDS = List.of(
            "빙수", "약과", "팥빙수", "카페", "커피", "베이커리", "빵", "케이크", "디저트",
            "아이스크림", "마카롱", "와플", "도넛", "찻집", "다방", "젤라또", "호떡", "쿠키",
            "cafe", "coffee", "bakery", "dessert");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm").withResolverStyle(ResolverStyle.STRICT);

    private final AttractionMapper mapper;

    record Routed(List<ItineraryDraft.Day> days, CandidatePool pool, List<String> warnings) {
    }

    Routed plan(List<ItineraryDraft.Day> days, NormalizedRequest req, CandidatePool pool, List<JudgedIssue> issues) {
        return plan(days, req, pool, issues, Set.of());
    }

    /** removed: 사용자가 AI 수정으로 뺀 장소 번호. 오후 보충·가까운 식당 고르기에서 다시 뽑지 않는다. */
    Routed plan(List<ItineraryDraft.Day> days, NormalizedRequest req, CandidatePool pool, List<JudgedIssue> issues,
            Set<Integer> removed) {
        ItineraryTheme theme = ItineraryTheme.from(req.style());
        boolean foodie = ItineraryTheme.foodie(req.style());
        boolean easy = EditNote.isEase(req.style());
        // 종류로 부탁한 곳("애월 카페")으로 고른 후보는 가까운 다른 식당으로 바꾸지 않는다
        Set<Integer> wanted = pool.wants().values().stream().flatMap(List::stream).collect(Collectors.toSet());
        List<ItineraryDraft.Day> ordered = DayRouteOrderer.order(theme.limit(days, pool, req.places()), pool);
        Map<Integer, Candidate> byNo = new HashMap<>();
        pool.attractions().forEach(c -> byNo.put(c.attractionNo(), c));
        Set<Integer> reserved = ordered.stream().flatMap(d -> d.items().stream())
                .map(ItineraryDraft.Item::attractionNo).collect(Collectors.toSet());
        Set<Integer> used = new HashSet<>();
        // 뺀 장소는 보충·식당 교체에서 쓰지 않는 것으로 취급한다 (LLM 결과에 들어 있는 장소는 제외 대상이 아님)
        Set<Integer> blocked = new HashSet<>(removed == null ? Set.<Integer>of() : removed);
        blocked.removeAll(reserved);
        // 사용자가 요청 장소로 다시 적은 이름은 막지 않는다
        blocked.removeIf(no -> byNo.get(no) != null && ItineraryTheme.requested(req.places(), byNo.get(no).name()));
        List<Candidate> candidates = new ArrayList<>(pool.attractions());
        List<ItineraryDraft.Day> result = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        int totalDays = ordered.size();
        Candidate overnight = null;
        for (ItineraryDraft.Day day : ordered) {
            List<ItineraryDraft.Item> items = new ArrayList<>();
            Candidate previous = null;
            int available = 10 * 60;
            boolean hadMeal = false;
            boolean hadMarket = false;
            boolean hasLodging = false;
            var fixedVisits = new ArrayDeque<>(day.items().stream()
                    .filter(item -> item.fixedTime() && byNo.containsKey(item.attractionNo())
                            && minutes(item.time(), -1) >= 0).toList());
            for (ItineraryDraft.Item item : day.items()) {
                boolean fixedTime = fixedVisits.peekFirst() == item;
                if (fixedTime) {
                    fixedVisits.removeFirst();
                }
                Candidate original = byNo.get(item.attractionNo());
                if (original == null || item.name() == null || item.name().isBlank()
                        || used.contains(original.attractionNo())) {
                    continue;
                }
                boolean requested = fixedTime || ItineraryTheme.requested(req.places(), item.name())
                        || wanted.contains(original.attractionNo());
                // 같은 날 전통시장이 2곳 이상 겹치지 않게 완화 (사용자가 직접 요청한 장소는 유지)
                if (isMarket(original.name()) && hadMarket && !requested) {
                    continue;
                }
                int hint = minutes(item.time(), available);
                // 점심과 저녁 사이의 카페·간식은 식사로 세지 않는다 (식사로 보면 저녁 시각까지 밀리고 식당으로 바뀐다)
                boolean snack = original.contentTypeId() == RESTAURANT && hadMeal && hint >= SNACK_FROM && hint < SNACK_TO
                        && (foodie || requested || isDessertOrCafe(original.name()));
                boolean meal = original.contentTypeId() == RESTAURANT && !snack;
                boolean isDinner = meal && (hadMeal || hint >= 16 * 60);
                Candidate place = original;
                // 먹거리 여행에서는 고른 가게가 너무 멀지 않으면 그대로 둔다
                boolean pickNearby = !requested && !(foodie && previous != null && !isDessertOrCafe(original.name())
                        && distance(previous, original) <= FOODIE_KEEP_KM);
                if (meal && previous != null && pickNearby) {
                    place = nearbyMeal(previous, original, req, reserved, used, blocked, issues, isDinner);
                }
                // 오후에 저녁까지 빈 시간이 길면 근처 테마 장소를 하나 보태거나 저녁 시각을 앞당긴다
                if (isDinner && !easy && !fixedTime && fixedVisits.isEmpty() && previous != null && available >= AFTERNOON_START
                        && DINNER - (available + travelMinutes(previous, place, req.transport())) >= LONG_GAP_MIN) {
                    Candidate filler = nearbyAfternoonFiller(previous, theme, candidates, reserved, used, blocked, issues, hadMarket);
                    if (filler != null) {
                        int fillerStart = available + travelMinutes(previous, filler, req.transport());
                        int fillerEnd = fillerStart + FILLER_STAY_MIN;
                        if (fillerEnd + travelMinutes(filler, place, req.transport()) + 60 <= DAY_END) {
                            used.add(filler.attractionNo());
                            available = fillerEnd;
                            previous = filler;
                            hadMarket |= isMarket(filler.name());
                            items.add(new ItineraryDraft.Item(items.size() + 1, filler.attractionNo(), filler.name(),
                                    ContentTypeLabel.of(filler.contentTypeId()),
                                    LocalTime.ofSecondOfDay(fillerStart * 60L).format(TIME), FILLER_STAY_MIN,
                                    theme.active() ? "오후에 들르기 좋은 근처 테마 장소예요" : "오후에 들르기 좋은 근처 장소예요",
                                    null));
                            if (pickNearby) {
                                place = nearbyMeal(previous, original, req, reserved, used, blocked, issues, true);
                            }
                        }
                    }
                }
                int start = previous == null ? hint : available + travelMinutes(previous, place, req.transport());
                if (fixedTime && start > hint) {
                    warnings.add(day.dayNo() + "일차에 " + item.name() + "의 고정 시각에 맞출 수 없어요");
                    continue;
                }
                if (fixedTime) {
                    start = hint;
                } else if (meal) {
                    int mealFloor = NOON;
                    if (isDinner) {
                        boolean stillLongAfternoonGap = previous != null && available >= AFTERNOON_START
                                && DINNER - start >= LONG_GAP_MIN;
                        mealFloor = stillLongAfternoonGap ? EARLY_DINNER : DINNER;
                    }
                    start = Math.max(start, mealFloor);
                }
                int defaultStay = meal ? 60 : 90;
                int stay = item.stayMin() > 0 && item.stayMin() <= DAY_END ? item.stayMin() : defaultStay;
                var nextFixed = fixedVisits.peekFirst();
                if (!fixedTime && nextFixed != null && start + stay
                        + travelMinutes(place, byNo.get(nextFixed.attractionNo()), req.transport())
                        > minutes(nextFixed.time(), DAY_END)) {
                    warnings.add(day.dayNo() + "일차에 고정 시각을 맞추기 위해 " + item.name() + "을(를) 뺐어요");
                    continue;
                }
                if (start + stay > DAY_END) {
                    warnings.add(day.dayNo() + "일차에 시간이 부족해 일부 장소를 뺐어요");
                    break;
                }
                boolean replaced = place.attractionNo() != original.attractionNo();
                if (replaced && byNo.putIfAbsent(place.attractionNo(), place) == null) {
                    candidates.add(place);
                }
                used.add(place.attractionNo());
                available = start + stay;
                previous = place;
                hadMeal |= meal;
                hadMarket |= isMarket(place.name());
                hasLodging |= place.contentTypeId() == LODGING;
                items.add(new ItineraryDraft.Item(items.size() + 1, place.attractionNo(), place.name(), item.contentType(),
                        LocalTime.ofSecondOfDay(start * 60L).format(TIME), stay,
                        replaced ? "근처 식당이에요" : item.reason(), replaced ? null : item.indoorAlt(),
                        null, null, fixedTime));
            }
            // 1박 이상 여행에서 마지막 날이 아닌데 숙소가 빠졌으면 근처 숙소 후보를 1곳 제안한다
            if (totalDays >= 2 && day.dayNo() < totalDays && !hasLodging && previous != null) {
                Candidate lodging = nearbyLodging(previous, candidates, reserved, used, blocked, issues);
                if (lodging != null) {
                    int lodgingStart = Math.max(available + travelMinutes(previous, lodging, req.transport()), LODGING_TIME);
                    if (lodgingStart + 60 <= DAY_END) {
                        used.add(lodging.attractionNo());
                        items.add(new ItineraryDraft.Item(items.size() + 1, lodging.attractionNo(), lodging.name(),
                                ContentTypeLabel.of(LODGING),
                                LocalTime.ofSecondOfDay(lodgingStart * 60L).format(TIME), 60,
                                day.dayNo() + "일차 일정을 마치고 머물기 좋은 근처 숙소예요", null));
                    }
                }
            }
            int dayStart = items.isEmpty() ? available : minutes(items.getFirst().time(), available);
            List<ItineraryDraft.Item> improved = DayRouteOrderer.improveFinal(items, byNo, overnight,
                    sequence -> reschedule(sequence, byNo, dayStart, req.transport()));
            if (log.isDebugEnabled()) {
                log.debug("Draft route day {} before={} after={}", day.dayNo(),
                        routeMetrics(items, byNo, overnight), routeMetrics(improved, byNo, overnight));
            }
            result.add(new ItineraryDraft.Day(day.dayNo(), day.date(), day.weather(), improved));
            Candidate last = improved.isEmpty() ? null : byNo.get(improved.getLast().attractionNo());
            overnight = last != null && last.contentTypeId() == LODGING ? last : null;
        }
        return new Routed(result, new CandidatePool(candidates, pool.hotplaces(), pool.reviews(),
                pool.weather(), pool.news(), pool.notes(), pool.wants()), warnings);
    }

    private record RouteMetrics(long meters, int inwardLegs, int legs) {
    }

    private static RouteMetrics routeMetrics(List<ItineraryDraft.Item> items, Map<Integer, Candidate> byNo,
            Candidate departure) {
        if (items.isEmpty()) {
            return new RouteMetrics(0, 0, 0);
        }
        Candidate origin = departure == null ? byNo.get(items.getFirst().attractionNo()) : departure;
        Candidate previous = departure;
        double km = 0;
        int inward = 0;
        int legs = 0;
        for (ItineraryDraft.Item item : items) {
            Candidate place = byNo.get(item.attractionNo());
            if (previous != null) {
                km += distance(previous, place);
                inward += distance(origin, previous) - distance(origin, place) >= 0.1 ? 1 : 0;
                legs++;
            }
            previous = place;
        }
        return new RouteMetrics(Math.round(km * 1000), inward, legs);
    }

    /** 순서 후보는 기존 식사·숙박·고정 방문 시각에 맞출 수 있어야 한다. */
    private static List<ItineraryDraft.Item> reschedule(List<ItineraryDraft.Item> sequence,
            Map<Integer, Candidate> byNo, int dayStart, String transport) {
        List<ItineraryDraft.Item> scheduled = new ArrayList<>();
        int available = dayStart;
        Candidate previous = null;
        for (ItineraryDraft.Item item : sequence) {
            Candidate place = byNo.get(item.attractionNo());
            int start = previous == null ? available : available + travelMinutes(previous, place, transport);
            if (DayRouteOrderer.isTimeAnchor(item, place)) {
                int anchor = minutes(item.time(), -1);
                if (start > anchor) {
                    return null;
                }
                start = anchor;
            }
            available = start + item.stayMin();
            if (available > DAY_END) {
                return null;
            }
            scheduled.add(item.scheduled(scheduled.size() + 1, LocalTime.ofSecondOfDay(start * 60L).format(TIME)));
            previous = place;
        }
        return scheduled;
    }

    private Candidate nearbyAfternoonFiller(Candidate previous, ItineraryTheme theme, List<Candidate> candidates,
            Set<Integer> reserved, Set<Integer> used, Set<Integer> blocked, List<JudgedIssue> issues, boolean hadMarket) {
        return candidates.stream()
                .filter(c -> c.contentTypeId() != RESTAURANT && c.contentTypeId() != LODGING)
                .filter(c -> !reserved.contains(c.attractionNo()) && !used.contains(c.attractionNo()))
                .filter(c -> !blocked.contains(c.attractionNo()))
                .filter(c -> !hadMarket || !isMarket(c.name()))
                .filter(c -> !avoid(c, issues))
                .filter(c -> !theme.active() || theme.matches(c))
                .filter(c -> distance(previous, c) <= FILLER_MAX_KM)
                .min(Comparator.comparingDouble(c -> distance(previous, c)))
                .orElse(null);
    }

    private Candidate nearbyLodging(Candidate previous, List<Candidate> candidates,
            Set<Integer> reserved, Set<Integer> used, Set<Integer> blocked, List<JudgedIssue> issues) {
        return candidates.stream()
                .filter(c -> c.contentTypeId() == LODGING)
                .filter(c -> !reserved.contains(c.attractionNo()) && !used.contains(c.attractionNo()))
                .filter(c -> !blocked.contains(c.attractionNo()))
                .filter(c -> !avoid(c, issues))
                .min(Comparator.comparingDouble(c -> distance(previous, c)))
                .orElse(null);
    }

    private Candidate nearbyMeal(Candidate previous, Candidate original, NormalizedRequest req, Set<Integer> reserved,
            Set<Integer> used, Set<Integer> blocked, List<JudgedIssue> issues, boolean isDinner) {
        RegionScope scope = req.region();
        try {
            List<Candidate> nearby = mapper.selectNearbyRestaurants(scope.sidoCode(), scope.gugunCode(), previous.lat(), previous.lng(), 0.12, 20)
                    .stream().filter(a -> !reserved.contains(a.getNo()) && !used.contains(a.getNo())
                            && !blocked.contains(a.getNo()))
                    .filter(a -> scope.covers(a.getSiGunGuCode()))
                    .filter(CandidateCollector::hasPosition).map(CandidateCollector::toCandidate)
                    .filter(c -> !avoid(c, issues) && !FoodAvoid.blocks(req.avoid(), c))
                    .toList();
            // 식사 시간대(특히 저녁)에는 카페·빙수·디저트 대신 일반 식당을 우선한다
            List<Candidate> properMeals = nearby.stream().filter(c -> !isDessertOrCafe(c.name())).toList();
            List<Candidate> pool = properMeals.isEmpty() ? nearby : properMeals;
            boolean origIsDessert = isDessertOrCafe(original.name());
            return pool.stream()
                    .min(Comparator.comparingDouble(c -> distance(previous, c)))
                    .filter(c -> (isDinner && origIsDessert && !isDessertOrCafe(c.name()))
                            || distance(previous, c) < distance(previous, original))
                    .orElse(original);
        } catch (RuntimeException e) {
            log.warn("일정 주변 식당 조회 실패" + ": {}", e.getClass().getSimpleName());
            return original;
        }
    }

    static boolean isDessertOrCafe(String name) {
        if (name == null || name.isBlank()) {
            return false;
        }
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        return DESSERT_WORDS.stream().anyMatch(lower::contains);
    }

    static boolean isMarket(String name) {
        return name != null && name.contains("시장");
    }

    private static boolean avoid(Candidate candidate, List<JudgedIssue> issues) {
        String location = DraftWarnings.key(candidate.name()) + " " + DraftWarnings.key(candidate.addr());
        return issues.stream().filter(issue -> "AVOID".equalsIgnoreCase(issue.kind()))
                .map(issue -> DraftWarnings.key(issue.target()))
                .anyMatch(target -> !target.isEmpty() && location.contains(target));
    }

    static int minutes(String time, int fallback) {
        if (time != null) {
            try {
                return LocalTime.parse(time, TIME).toSecondOfDay() / 60;
            } catch (DateTimeParseException e) {
                // 시각이 없거나 읽을 수 없으면 계산한 시각부터 시작한다.
            }
        }
        return fallback;
    }

    /** 이동수단별 추정 시간을 5분 단위로 올린다. 수단 미정이면 저장한 계획의 기본값과 같은 대중교통으로 본다. */
    static int travelMinutes(Candidate from, Candidate to, String transport) {
        double km = distance(from, to);
        String mode = transport == null ? "TRANSIT" : transport;
        double minutes = TravelEstimator.minutes(km, TravelEstimator.modeFor(km, mode, true));
        return Math.max(1, (int) Math.ceil(minutes / 5)) * 5;
    }

    private static double distance(Candidate from, Candidate to) {
        return GeoUtil.km(from.lat(), from.lng(), to.lat(), to.lng());
    }
}
