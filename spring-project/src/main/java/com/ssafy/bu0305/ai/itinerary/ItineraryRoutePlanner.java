package com.ssafy.bu0305.ai.itinerary;

import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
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
    private static final int LONG_GAP_MIN = 90;
    private static final int FILLER_STAY_MIN = 60;
    private static final double FILLER_MAX_KM = 15.0;
    private static final int DAY_END = 24 * 60;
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
        for (ItineraryDraft.Day day : ordered) {
            List<ItineraryDraft.Item> items = new ArrayList<>();
            Candidate previous = null;
            int available = 10 * 60;
            boolean hadMeal = false;
            for (ItineraryDraft.Item item : day.items()) {
                Candidate original = byNo.get(item.attractionNo());
                if (original == null || item.name() == null || item.name().isBlank()
                        || used.contains(original.attractionNo())) {
                    continue;
                }
                boolean meal = original.contentTypeId() == RESTAURANT;
                Candidate place = original;
                if (meal && previous != null && !ItineraryTheme.requested(req.places(), item.name())) {
                    place = nearbyMeal(previous, original, req.region(), reserved, used, blocked, issues);
                }
                int hint = minutes(item.time(), available);
                boolean isDinner = meal && (hadMeal || hint >= 16 * 60);
                // 오후에 저녁까지 빈 시간이 길면 근처 테마 장소를 하나 보태거나 저녁 시각을 앞당긴다
                if (isDinner && previous != null && available >= AFTERNOON_START
                        && DINNER - (available + travelMinutes(previous, place)) >= LONG_GAP_MIN) {
                    Candidate filler = nearbyAfternoonFiller(previous, theme, candidates, reserved, used, blocked, issues);
                    if (filler != null) {
                        int fillerStart = available + travelMinutes(previous, filler);
                        int fillerEnd = fillerStart + FILLER_STAY_MIN;
                        if (fillerEnd + travelMinutes(filler, place) + 60 <= DAY_END) {
                            used.add(filler.attractionNo());
                            available = fillerEnd;
                            previous = filler;
                            items.add(new ItineraryDraft.Item(items.size() + 1, filler.attractionNo(), filler.name(),
                                    ContentTypeLabel.of(filler.contentTypeId()),
                                    LocalTime.ofSecondOfDay(fillerStart * 60L).format(TIME), FILLER_STAY_MIN,
                                    theme.active() ? "오후에 들르기 좋은 근처 테마 장소예요" : "오후에 들르기 좋은 근처 장소예요",
                                    null));
                            if (!ItineraryTheme.requested(req.places(), item.name())) {
                                place = nearbyMeal(previous, original, req.region(), reserved, used, blocked, issues);
                            }
                        }
                    }
                }
                int start = previous == null ? hint : available + travelMinutes(previous, place);
                if (meal) {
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
                items.add(new ItineraryDraft.Item(items.size() + 1, place.attractionNo(), place.name(), item.contentType(),
                        LocalTime.ofSecondOfDay(start * 60L).format(TIME), stay,
                        replaced ? "직전 장소에서 가까운 식당이에요" : item.reason(), replaced ? null : item.indoorAlt()));
            }
            result.add(new ItineraryDraft.Day(day.dayNo(), day.date(), day.weather(), items));
        }
        return new Routed(result, new CandidatePool(candidates, pool.hotplaces(), pool.reviews(),
                pool.weather(), pool.news(), pool.notes()), warnings);
    }

    private Candidate nearbyAfternoonFiller(Candidate previous, ItineraryTheme theme, List<Candidate> candidates,
            Set<Integer> reserved, Set<Integer> used, Set<Integer> blocked, List<JudgedIssue> issues) {
        return candidates.stream()
                .filter(c -> c.contentTypeId() != RESTAURANT && c.contentTypeId() != LODGING)
                .filter(c -> !reserved.contains(c.attractionNo()) && !used.contains(c.attractionNo()))
                .filter(c -> !blocked.contains(c.attractionNo()))
                .filter(c -> !avoid(c, issues))
                .filter(c -> !theme.active() || theme.matches(c))
                .filter(c -> distance(previous, c) <= FILLER_MAX_KM)
                .min(Comparator.comparingDouble(c -> distance(previous, c)))
                .orElse(null);
    }

    private Candidate nearbyMeal(Candidate previous, Candidate original, RegionScope scope, Set<Integer> reserved,
            Set<Integer> used, Set<Integer> blocked, List<JudgedIssue> issues) {
        try {
            return mapper.selectNearbyRestaurants(scope.sidoCode(), scope.gugunCode(), previous.lat(), previous.lng(), 0.12, 20)
                    .stream().filter(a -> !reserved.contains(a.getNo()) && !used.contains(a.getNo())
                            && !blocked.contains(a.getNo()))
                    .filter(CandidateCollector::hasPosition).map(CandidateCollector::toCandidate)
                    .filter(c -> !avoid(c, issues))
                    .min(Comparator.comparingDouble(c -> distance(previous, c)))
                    .filter(c -> distance(previous, c) < distance(previous, original)).orElse(original);
        } catch (RuntimeException e) {
            log.warn("일정 주변 식당 조회 실패", e);
            return original;
        }
    }

    private static boolean avoid(Candidate candidate, List<JudgedIssue> issues) {
        String location = DraftWarnings.key(candidate.name()) + " " + DraftWarnings.key(candidate.addr());
        return issues.stream().filter(issue -> "AVOID".equalsIgnoreCase(issue.kind()))
                .map(issue -> DraftWarnings.key(issue.target()))
                .anyMatch(target -> !target.isEmpty() && location.contains(target));
    }

    private static int minutes(String time, int fallback) {
        if (time != null) {
            try {
                return LocalTime.parse(time, TIME).toSecondOfDay() / 60;
            } catch (DateTimeParseException e) {
                // 시각이 없거나 읽을 수 없으면 계산한 시각부터 시작한다.
            }
        }
        return fallback;
    }

    /** 직선거리와 시속 30km로 어림잡아 5분 단위로 올린다. */
    private static int travelMinutes(Candidate from, Candidate to) {
        return Math.max(1, (int) Math.ceil(distance(from, to) * 2 / 5)) * 5;
    }

    private static double distance(Candidate from, Candidate to) {
        return GeoUtil.km(from.lat(), from.lng(), to.lat(), to.lng());
    }
}
