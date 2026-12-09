package com.ssafy.bu0305.ai.itinerary;

import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.itinerary.CandidatePool.Candidate;
import com.ssafy.bu0305.util.GeoUtil;

/** 간단 모드 : AI 없이 인기도·거리만으로 일정을 만든다. 관광지가 떨어지면 일수를 줄여 돌려준다. */
@Component
public class SimpleComposer {

    private static final int PER_DAY = 4;
    private static final int RESTAURANT = 39;
    private static final int LODGING = 32;

    public List<ItineraryDraft.Day> compose(NormalizedRequest req, CandidatePool pool) {
        int dayCount = (int) ChronoUnit.DAYS.between(req.start(), req.end()) + 1;
        ItineraryTheme theme = ItineraryTheme.from(req.style());
        Comparator<Candidate> byTheme = Comparator.comparing(c -> theme.active() && !theme.matches(c));
        List<Candidate> attractions = new ArrayList<>(pool.attractions().stream()
                .filter(c -> c.contentTypeId() != RESTAURANT && c.contentTypeId() != LODGING)
                .sorted(byTheme.thenComparing(Comparator.comparingInt(Candidate::popularity).reversed())).toList());
        List<Candidate> restaurants = new ArrayList<>(
                pool.attractions().stream().filter(c -> c.contentTypeId() == RESTAURANT).toList());
        List<Candidate> lodgings = new ArrayList<>(
                pool.attractions().stream().filter(c -> c.contentTypeId() == LODGING).toList());
        boolean province = req.region().kind() == RegionScope.Kind.PROVINCE;

        List<ItineraryDraft.Day> days = new ArrayList<>();
        for (int d = 1; d <= dayCount && !attractions.isEmpty(); d++) {
            Candidate seed = attractions.remove(0);
            List<Candidate> picked = new ArrayList<>();
            picked.add(seed);
            boolean hasMarket = ItineraryRoutePlanner.isMarket(seed.name());
            List<Candidate> rest = attractions.stream()
                    .filter(c -> !province || Objects.equals(c.gugunCode(), seed.gugunCode()))
                    .sorted(byTheme.thenComparingDouble(c -> dist(seed, c)))
                    .toList();
            for (Candidate cand : rest) {
                if (picked.size() >= PER_DAY) {
                    break;
                }
                if (hasMarket && ItineraryRoutePlanner.isMarket(cand.name())) {
                    continue;
                }
                picked.add(cand);
                hasMarket |= ItineraryRoutePlanner.isMarket(cand.name());
            }
            attractions.removeAll(picked);
            List<Candidate> meals = province
                    ? restaurants.stream().filter(r -> Objects.equals(r.gugunCode(), seed.gugunCode())).toList()
                    : restaurants;
            Candidate lunch = nearestMeal(meals, picked);
            if (lunch != null) {
                restaurants.remove(lunch);
                meals = meals.stream().filter(r -> r != lunch).toList();
            }
            Candidate dinner = nearestMeal(meals, picked);
            if (dinner != null) {
                restaurants.remove(dinner);
            }
            Candidate stay = null;
            if (dayCount >= 2 && d < dayCount && !lodgings.isEmpty()) {
                stay = nearest(lodgings, picked);
                if (stay != null) {
                    lodgings.remove(stay);
                }
            }
            days.add(new ItineraryDraft.Day(d, req.start().plusDays(d - 1), null, build(picked, lunch, dinner, stay)));
        }
        return days;
    }

    /** 10:00 부터 2시간 간격 : 관광1, 점심(12:00), 관광2, 관광3, 저녁(18:00), 관광4, (1박 이상이면) 숙소. 음식점이 없으면 그 칸은 건너뛴다 */
    private static List<ItineraryDraft.Item> build(List<Candidate> a, Candidate lunch, Candidate dinner, Candidate stay) {
        List<ItineraryDraft.Item> items = new ArrayList<>();
        addAt(items, a, 0, "10:00");
        add(items, lunch, "12:00");
        addAt(items, a, 1, "14:00");
        addAt(items, a, 2, "16:00");
        add(items, dinner, "18:00");
        addAt(items, a, 3, "20:00");
        add(items, stay, "21:30");
        return items;
    }

    private static void addAt(List<ItineraryDraft.Item> items, List<Candidate> a, int idx, String time) {
        if (idx < a.size()) {
            add(items, a.get(idx), time);
        }
    }

    private static void add(List<ItineraryDraft.Item> items, Candidate c, String time) {
        if (c == null) {
            return;
        }
        boolean meal = c.contentTypeId() == RESTAURANT;
        boolean lodging = c.contentTypeId() == LODGING;
        String reason = meal ? "근처에서 식사하기 좋은 곳이에요"
                : lodging ? "일정을 마치고 머물기 좋은 근처 숙소예요"
                : "인기가 많은 관광지예요";
        items.add(new ItineraryDraft.Item(items.size() + 1, c.attractionNo(), c.name(),
                ContentTypeLabel.of(c.contentTypeId()), time, (meal || lodging) ? 60 : 90,
                reason, null));
    }

    private static Candidate nearestMeal(List<Candidate> pool, List<Candidate> day) {
        List<Candidate> mainMeals = pool.stream().filter(c -> !ItineraryRoutePlanner.isDessertOrCafe(c.name())).toList();
        return nearest(mainMeals.isEmpty() ? pool : mainMeals, day);
    }

    private static Candidate nearest(List<Candidate> pool, List<Candidate> day) {
        return pool.stream().min(Comparator.comparingDouble(
                r -> day.stream().mapToDouble(x -> dist(r, x)).min().orElse(Double.MAX_VALUE))).orElse(null);
    }

    private static double dist(Candidate a, Candidate b) {
        return GeoUtil.km(a.lat(), a.lng(), b.lat(), b.lng());
    }
}
