package com.ssafy.bu0305.ai.itinerary;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.ssafy.bu0305.ai.itinerary.CandidatePool.Candidate;
import com.ssafy.bu0305.ai.itinerary.ItineraryComposer.EditOp;
import com.ssafy.bu0305.util.GeoUtil;

/**
 * 짜여 있는 일정에 편집만 적용한다. 편집이 닿지 않은 장소·날·시각은 그대로 남고, 끼워 넣은 곳 때문에 겹칠 때만 뒤 시각을 미룬다.
 * 시간이 모자라면 새로 넣으려던 곳을 포기하지, 있던 곳을 빼지 않는다.
 */
final class DraftEditor {

    private static final int RESTAURANT = 39;
    private static final int LODGING = 32;
    private static final int DAY_END = 24 * 60;
    private static final int DAY_START = 10 * 60;
    private static final int LATEST_SIGHT = 19 * 60;
    private static final int LATEST_LODGING = 23 * 60 + 30;
    private static final int SHORT_STAY = 60;
    private static final int MORNING = 9 * 60;
    private static final double NEAR_KM = 5.0;
    private static final double REPLACE_KM = 15.0;
    private static final List<String> OP_ORDER = List.of("TIME", "REMOVE", "REPLACE", "MOVE", "ADD");
    private static final int LATEST_LAST = 21 * 60; // "마지막에" 넣는 곳이 시작할 수 있는 가장 늦은 시각
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    /** 하루 : origin 은 기존 초안의 일차(새로 생긴 날은 0) */
    private static final class Work {
        final int origin;
        List<ItineraryDraft.Item> items;

        Work(int origin, List<ItineraryDraft.Item> items) {
            this.origin = origin;
            this.items = items;
        }
    }

    /** 기존 초안에서의 자리 */
    private record Spot(int day, int index, int start, int end, ItineraryDraft.Item item) {
    }

    private record Near(int day, Candidate place, double km) {
    }

    private final Map<Integer, Candidate> places = new HashMap<>();
    private final Map<Integer, Spot> before = new LinkedHashMap<>();
    private final Map<Integer, Integer> visitsBefore = new HashMap<>();
    private final Map<Integer, Integer> replaced = new LinkedHashMap<>();
    private final List<Work> days = new ArrayList<>();
    private final List<String> warnings = new ArrayList<>();
    private final Set<Integer> dismissed = new LinkedHashSet<>(); // 사용자가 빼거나 바꿔 달라고 한 곳
    private final EditNote note;
    private final String transport;
    private final List<String> avoid;
    private final List<String> asked; // 이번에 이름으로 부탁한 곳
    private int maxShift = 120;
    private boolean onlyAvoided;
    private Set<Integer> mustSee = Set.of(); // 느슨하게 할 때 남길 대표 명소
    private final List<String> keepNames; // 사용자가 부탁해 넣은 곳 이름 : 느슨하게 할 때 먼저 빼지 않는다
    private Map<Integer, Integer> openFromByDay = Map.of(); // 이동하는 날(0-based)의 시작 가능 시각(분)
    private double maxCityKm = Double.MAX_VALUE; // 여러 도시 초안일 때 그날 장소에서 허용하는 최대 거리(km)

    DraftEditor(List<ItineraryDraft.Day> base, CandidatePool pool, EditNote note, NormalizedRequest req,
            List<String> keepNames) {
        this.note = note;
        this.transport = req.transport();
        this.avoid = req.avoid();
        this.asked = req.places() == null ? List.of() : req.places();
        this.keepNames = keepNames;
        for (ItineraryDraft.Day d : base) {
            List<ItineraryDraft.Item> items = d.items() == null ? List.of() : d.items();
            days.add(new Work(d.dayNo(), items));
            visitsBefore.put(d.dayNo(), visits(items).size());
            for (int i = 0; i < items.size(); i++) {
                ItineraryDraft.Item it = items.get(i);
                int start = ItineraryRoutePlanner.minutes(it.time(), -1);
                before.put(it.attractionNo(), new Spot(d.dayNo(), i, start, start + it.stayMin(), it));
                if (it.lat() != null && it.lng() != null) {
                    places.put(it.attractionNo(), new Candidate(it.attractionNo(), it.name(), typeOf(it), it.lat(),
                            it.lng(), null, null, 0));
                }
            }
        }
        pool.attractions().forEach(c -> places.put(c.attractionNo(), c));
    }

    /** "한 명이 해산물 못 먹어 바꿔줘" : 그 음식의 식당만 바꾸고 해당하지 않는 곳은 바꾸지 않는다 */
    void onlyAvoided() {
        onlyAvoided = true;
    }

    /** 느슨하게 할 때 AI 가 대표 명소로 꼽은 곳은 다른 볼거리가 있는 한 빼지 않는다 */
    void mustSee(List<Integer> attractionNos) {
        mustSee = new HashSet<>(attractionNos);
    }

    /** 새로 짠 일정을 채울 때는 식사 시각이 크게 밀리지 않게 더 엄하게 본다 */
    DraftEditor maxShift(int minutes) {
        maxShift = minutes;
        return this;
    }

    /** 여러 도시 이동일(0-based)은 openFrom 전에는 아무것도 두지 않는다 */
    DraftEditor openFrom(Map<Integer, Integer> openFromByDay) {
        this.openFromByDay = openFromByDay == null ? Map.of() : openFromByDay;
        return this;
    }

    /** 여러 도시 초안에서 그날 장소들과 너무 먼(60km 초과) 후보는 넣거나 옮기지 않는다 */
    DraftEditor maxCityKm(double km) {
        this.maxCityKm = km;
        return this;
    }

    // ---------- 편집 명령 ----------

    /** 시각 변경 → 빼기·바꾸기 → 옮기기 → 더하기 순서로 적용한다. 말하지 않은 날·장소를 건드리는 명령은 버린다 */
    void apply(List<EditOp> ops, List<WantFinder.Found> wants, boolean addRequested) {
        List<EditOp> sorted = ops.stream().filter(o -> o != null && o.op() != null)
                .filter(o -> OP_ORDER.contains(key(o)))
                .sorted(Comparator.comparingInt(o -> OP_ORDER.indexOf(key(o)))).toList();
        retime(sorted.stream().filter(o -> key(o).equals("TIME")).toList());
        for (EditOp o : sorted) {
            switch (key(o)) {
                case "REMOVE" -> remove(o);
                case "REPLACE" -> replace(o);
                case "MOVE" -> move(o);
                case "ADD" -> addByOp(o, wants, addRequested);
                default -> {
                    // 시각 변경은 아래에서 하루씩 한꺼번에 적용한다
                }
            }
        }
    }

    /** 하루의 시각·머무는 시간 변경을 한꺼번에 적용하고 시각 순으로 다시 늘어놓는다 */
    private void retime(List<EditOp> ops) {
        for (int d = 0; d < days.size(); d++) {
            List<ItineraryDraft.Item> next = new ArrayList<>(days.get(d).items);
            boolean touched = false;
            for (EditOp o : ops) {
                int[] at = find(o.attractionNo());
                if (at == null || at[0] != d) {
                    continue;
                }
                ItineraryDraft.Item it = next.get(at[1]);
                if (!note.mentions(it.name()) && !(note.mayRetime() && note.allows(d + 1))) {
                    continue;
                }
                String time = valid(o.time()) ? o.time() : it.time();
                int stay = o.stayMin() != null && o.stayMin() > 0 && o.stayMin() <= 12 * 60 ? o.stayMin() : it.stayMin();
                next.set(at[1], copy(it, time, stay,
                        o.fixedTime() == null ? it.fixedTime() : o.fixedTime() && valid(time)));
                touched = true;
            }
            if (!touched) {
                continue;
            }
            next.sort(Comparator.comparing((ItineraryDraft.Item it) -> typeOf(it) == LODGING)
                    .thenComparingInt(it -> ItineraryRoutePlanner.minutes(it.time(), 0)));
            if (!commit(d, next, next.size())) {
                warnings.add((d + 1) + "일차는 말한 시각대로 맞출 수 없어 그대로 뒀어요");
            }
        }
    }

    private static String key(EditOp o) {
        return o.op().trim().toUpperCase(Locale.ROOT);
    }

    private void remove(EditOp o) {
        int[] at = find(o.attractionNo());
        if (at != null && removable(at)) {
            if (note.mentions(name(o.attractionNo())) || !note.relaxDays(null).contains(at[0] + 1)) {
                dismissed.add(o.attractionNo());
            }
            take(at);
        }
    }

    private void replace(EditOp o) {
        int[] at = find(o.attractionNo());
        Candidate next = fresh(o.newNo());
        if (at != null && next != null && removable(at)) {
            if (tooFar(at[0], next)) {
                warnings.add((at[0] + 1) + "일차 일정과 너무 멀어 " + next.name() + "으(로) 바꾸지 못했어요");
                return;
            }
            if (swap(at, next, o.reason())) {
                dismissed.add(o.attractionNo());
            }
        }
    }

    /** 빼거나 바꿔도 되는 곳인지 : 이름을 말했거나, 말한 날에 있고 빼 달라는 뜻이 있을 때만 */
    private boolean removable(int[] at) {
        ItineraryDraft.Item it = days.get(at[0]).items.get(at[1]);
        if (note.mentions(it.name()) || FoodAvoid.blocks(avoid, it.name(), typeOf(it))) {
            return true;
        }
        if (onlyAvoided || !note.allows(at[0] + 1) || !note.mayRemove() || it.fixedTime()) {
            return false;
        }
        if (note.relaxDays(null).contains(at[0] + 1)) {
            // 느슨하게 할 때 식사·숙소·부탁받아 넣은 곳은 남기고 볼거리부터, 너무 비지 않을 만큼만 줄인다
            Work w = days.get(at[0]);
            return typeOf(it) != LODGING && !isMeal(it) && !ItineraryTheme.requested(keepNames, it.name())
                    && (typeOf(it) == RESTAURANT || spare(sights(w.items)).contains(it))
                    && visits(w.items).size() > Math.max(2, relaxTarget(visitsBefore.getOrDefault(w.origin, 0)));
        }
        return true;
    }

    private void move(EditOp o) {
        int[] at = find(o.attractionNo());
        if (at == null || o.toDayNo() == null || o.toDayNo() < 1 || o.toDayNo() > days.size()) {
            return;
        }
        ItineraryDraft.Item it = days.get(at[0]).items.get(at[1]);
        if (!note.mentions(it.name())
                && !(note.mayMove() && note.allows(at[0] + 1) && note.allows(o.toDayNo()))) {
            return;
        }
        if (tooFar(o.toDayNo() - 1, place(it))) {
            warnings.add(o.toDayNo() + "일차 일정과 너무 멀어 " + it.name() + "을(를) 옮기지 못했어요");
            return;
        }
        boolean timed = valid(o.time());
        List<ItineraryDraft.Item> from = days.get(at[0]).items;
        take(at);
        if (!insert(o.toDayNo() - 1, copy(it, timed ? o.time() : it.time(), it.stayMin(),
                timed && (it.fixedTime() || Boolean.TRUE.equals(o.fixedTime()))), timed)) {
            days.get(at[0]).items = from;
            warnings.add(o.toDayNo() + "일차에 시간이 부족해 " + it.name() + "을(를) 옮기지 못했어요");
        }
    }

    private void addByOp(EditOp o, List<WantFinder.Found> wants, boolean addRequested) {
        Candidate c = fresh(o.newNo());
        if (c == null || o.dayNo() == null || o.dayNo() < 1 || o.dayNo() > days.size()) {
            return;
        }
        int day = o.dayNo() - 1;
        boolean newDay = days.get(day).origin == 0;
        if (!newDay && !addRequested && !note.mayAdd()) {
            return; // "널널하게"처럼 더해 달라는 말이 없는데 새 장소를 넣는 명령
        }
        if (!newDay && !note.allows(o.dayNo())) {
            if (note.days().size() != 1) {
                return;
            }
            day = note.days().iterator().next() - 1;
        }
        WantFinder.Found want = wants.stream().filter(w -> w.has(c.attractionNo())).findFirst().orElse(null);
        if (!newDay && !(wants.isEmpty() && asked.isEmpty()) && want == null && !ItineraryTheme.requested(asked, c.name()) && !note.mentions(c.name())
                && !note.fills()) {
            return; // 부탁한 곳을 못 넣는다고 부탁하지 않은 곳을 대신 넣지 않는다
        }
        String time = note.lastOfDay() || note.firstOfDay() ? defaultTime(day, c, null) : valid(o.time()) ? o.time() : defaultTime(day, c, want == null ? null : want.time());
        Candidate place = c;
        if (want != null && !Boolean.TRUE.equals(o.fixedTime())) {
            // 부탁한 종류의 곳이 그날 동선에서 멀면 더 가까운 같은 종류로, 날을 말하지 않았으면 가까운 날로 옮긴다
            double km = km(day, c, time);
            List<Integer> choices = note.days().isEmpty() && !newDay ? eligible() : List.of(day);
            Near near = km <= NEAR_KM ? null : nearest(want.hits(), choices, time).stream().findFirst().orElse(null);
            if (near != null && near.km() < km / 2) {
                place = near.place();
                day = near.day();
            }
        }
        if (!newDay && !note.wantsMore() && (want == null || want.anyMeal() || note.replaces()) && isMeal(place)
                && !ItineraryTheme.requested(asked, place.name())) {
            ItineraryDraft.Item meal = mealNear(day, time);
            if (meal != null) { // 그 끼니의 식당이 이미 있으면 하나 더 넣지 않고 있다고 알린다
                if (note.replaces()) {
                    return; // 바꿔 달라는 말이면 뒤에서 그 식당을 바꾼다
                }
                warnings.add("식당이 이미 있어요 (" + (day + 1) + "일차 " + meal.time() + " " + meal.name() + ")");
                return;
            }
        }
        if (tooFar(day, place)) {
            warnings.add((day + 1) + "일차 일정과 너무 멀어 " + place.name() + "을(를) 넣지 못했어요");
            return;
        }
        int stay = o.stayMin() != null && o.stayMin() > 0 && o.stayMin() <= 6 * 60 ? o.stayMin() : stayOf(place);
        String reason = o.reason() == null || o.reason().isBlank() || place != c ? "요청해서 넣은 곳이에요" : o.reason();
        if (!insert(day, item(place, time, stay, reason, Boolean.TRUE.equals(o.fixedTime()) && valid(o.time())),
                Boolean.TRUE.equals(o.fixedTime())) && want == null) { // 부탁한 종류는 뒤에서 다른 자리·다른 후보로 다시 넣어 본다
            warnings.add((day + 1) + "일차에 시간이 부족해 " + place.name() + "을(를) 넣지 못했어요");
        }
    }

    // ---------- 코드로 확인하고 채우는 부분 ----------

    /** 종류로 부탁한 곳마다 말한 날(없으면 모든 날)의 동선에서 가까운 후보를 추린다 */
    Map<String, List<Candidate>> shortlist(List<WantFinder.Found> wants) {
        Map<String, List<Candidate>> out = new LinkedHashMap<>();
        for (WantFinder.Found w : wants) {
            w.hits().forEach(c -> places.putIfAbsent(c.attractionNo(), c));
            Set<Candidate> near = new LinkedHashSet<>();
            for (int d : eligible()) {
                nearest(w.hits(), List.of(d), w.time()).stream().limit(4).forEach(n -> near.add(n.place()));
            }
            out.put(w.want(), List.copyOf(near));
        }
        return out;
    }

    /** 말한 날들이 모두 그 끼니의 식당을 이미 갖고 있으면 그 식당 이름, 아니면 null */
    String mealAlready(WantFinder.Found want) {
        int at = ItineraryRoutePlanner.minutes(want.time(), -1);
        if (at < 0 || !want.anyMeal()) {
            return null;
        }
        String name = null;
        for (int d : eligible()) {
            ItineraryDraft.Item meal = mealNear(d, want.time());
            if (meal == null) {
                return null;
            }
            name = (d + 1) + "일차 " + meal.time() + " " + meal.name();
        }
        return name;
    }

    /** 그날 같은 끼니(아침·점심·저녁)의 식당. 없으면 null */
    private ItineraryDraft.Item mealNear(int day, String time) {
        int part = partOfDay(ItineraryRoutePlanner.minutes(time, -1));
        return days.get(day).items.stream().filter(this::isMeal)
                .filter(it -> partOfDay(ItineraryRoutePlanner.minutes(it.time(), -1)) == part).findFirst().orElse(null);
    }

    private static int partOfDay(int minutes) {
        return minutes < 0 ? -1 : minutes < 10 * 60 + 30 ? 0 : minutes < 15 * 60 + 30 ? 1 : 2;
    }

    /** "점심은 막창집으로 바꿔줘" : 그 끼니의 식당을 부탁한 종류 중 가까운 곳으로 바꾼다. 바꿀 식당이 없으면 false */
    boolean replaceMeal(WantFinder.Found want) {
        if (!note.replaces() || want.hits().stream().noneMatch(DraftEditor::isMeal)) {
            return false;
        }
        record Swap(int[] at, Candidate next, double km) {
        }
        List<Swap> swaps = new ArrayList<>();
        for (int d : eligible()) {
            ItineraryDraft.Item meal = want.time() != null ? mealNear(d, want.time())
                    : days.get(d).items.stream().filter(this::isMeal).findFirst().orElse(null);
            Candidate here = meal == null ? null : place(meal);
            if (here != null) {
                int dayIdx = d;
                want.hits().stream().filter(DraftEditor::isMeal).filter(c -> fresh(c.attractionNo(), c) != null)
                        .filter(c -> !tooFar(dayIdx, c))
                        .forEach(c -> swaps.add(new Swap(find(meal.attractionNo()), c, dist(here, c))));
            }
        }
        swaps.sort(Comparator.comparingDouble(Swap::km));
        for (Swap s : swaps.stream().limit(20).toList()) {
            int old = days.get(s.at()[0]).items.get(s.at()[1]).attractionNo();
            if (swap(s.at(), s.next(), "요청해서 바꾼 곳이에요")) {
                dismissed.add(old);
                return true;
            }
        }
        return false;
    }

    /** 이번에 빼 달라고 한 곳. 다음 수정에서 다시 넣지 않는다 */
    Set<Integer> dismissed() {
        return dismissed.stream().filter(no -> find(no) == null).collect(Collectors.toSet());
    }

    /** 이번에 새로 들어온 곳 중에 있는지 */
    boolean addedAny(WantFinder.Found want) {
        return days.stream().flatMap(d -> d.items.stream())
                .anyMatch(it -> !before.containsKey(it.attractionNo()) && want.has(it.attractionNo()));
    }

    boolean contains(WantFinder.Found want) {
        return days.stream().flatMap(d -> d.items.stream()).anyMatch(it -> want.has(it.attractionNo()));
    }

    boolean containsName(String name) {
        return days.stream().flatMap(d -> d.items.stream())
                .anyMatch(it -> ItineraryTheme.requested(List.of(name), it.name()));
    }

    /** 이 구군의 볼거리가 일정에 하나뿐인지 */
    boolean onlyOneIn(Integer gugunCode) {
        return days.stream().flatMap(d -> d.items.stream()).map(this::place).filter(c -> c != null
                && c.contentTypeId() != RESTAURANT && c.contentTypeId() != LODGING
                && java.util.Objects.equals(gugunCode, c.gugunCode())).count() <= 1;
    }

    /** 이 구군의 장소가 일정에 있는지 */
    boolean visits(int gugunCode) {
        return days.stream().flatMap(d -> d.items.stream()).map(this::place)
                .anyMatch(c -> c != null && Integer.valueOf(gugunCode).equals(c.gugunCode()));
    }

    /** 말한 날(없으면 모든 날) 중 동선에서 가장 가까운 곳을 넣는다. 넣을 수 없으면 false */
    boolean addNearest(List<Candidate> hits, String time, String reason) {
        List<Near> near = new ArrayList<>();
        for (int d : eligible()) {
            nearest(hits, List.of(d), time).stream().limit(3).forEach(near::add);
        }
        Plan best = null;
        for (Near n : near) {
            Plan plan = plan(n.day(), item(n.place(), defaultTime(n.day(), n.place(), time), stayOf(n.place()), reason, false),
                    false);
            best = plan != null && (best == null || plan.cost() < best.cost()) ? plan : best;
        }
        return apply(best);
    }

    /** 넣을 시간이 없을 때 어느 곳과 바꾸면 들어가는지 ("2일차 제주곶자왈도립공원"). 실제로 바꾸지는 않는다. 없으면 null */
    String swapHint(List<Candidate> hits) {
        String hint = null;
        double best = Double.MAX_VALUE;
        for (int d : eligible()) {
            List<ItineraryDraft.Item> items = days.get(d).items;
            for (int i = 0; i < items.size(); i++) {
                ItineraryDraft.Item it = items.get(i);
                // 식당은 식사와, 그 밖의 곳은 볼거리와 바꾸는 것으로 본다
                boolean meal = !hits.isEmpty() && hits.getFirst().contentTypeId() == RESTAURANT
                        && !ItineraryRoutePlanner.isDessertOrCafe(hits.getFirst().name());
                if (typeOf(it) == LODGING || it.fixedTime() || ItineraryTheme.requested(keepNames, it.name())
                        || (meal ? !isMeal(it) : typeOf(it) == RESTAURANT)) {
                    continue;
                }
                for (Near n : nearest(hits, List.of(d), it.time()).stream().limit(1).toList()) {
                    List<ItineraryDraft.Item> next = new ArrayList<>(items);
                    next.set(i, item(n.place(), it.time(), it.stayMin(), "", false));
                    if (n.km() < best && schedule(d, next, i) != null) {
                        best = n.km();
                        hint = (d + 1) + "일차 " + plain(it.name());
                    }
                }
            }
        }
        return hint;
    }

    /**
     * 새로 짠 일정에서만 쓴다 : 더 넣을 시간이 없으면 이동이 가장 적게 느는 볼거리 하나와 바꾼다.
     * keep 에 맞는 곳(부탁한 구군의 하나뿐인 장소 등)은 바꾸지 않는다
     */
    boolean swapNearest(List<Candidate> hits, java.util.function.Predicate<Candidate> keep, String reason) {
        record Swap(int[] at, Candidate next, double km) {
        }
        List<Swap> swaps = new ArrayList<>();
        for (int d = 0; d < days.size(); d++) {
            List<ItineraryDraft.Item> items = days.get(d).items;
            for (int i = 0; i < items.size(); i++) {
                Candidate here = place(items.get(i));
                if (here == null || here.contentTypeId() == RESTAURANT || here.contentTypeId() == LODGING
                        || items.get(i).fixedTime() || keep.test(here)
                        || ItineraryRoutePlanner.minutes(items.get(i).time(), 0) > LATEST_SIGHT
                        || ItineraryTheme.requested(keepNames, here.name())) {
                    continue;
                }
                Candidate prev = i > 0 ? place(items.get(i - 1)) : null;
                Candidate next = i + 1 < items.size() ? place(items.get(i + 1)) : null;
                for (Candidate c : hits) {
                    if (fresh(c.attractionNo(), c) != null && !tooFar(d, c)) {
                        swaps.add(new Swap(new int[] { d, i }, c, dist(prev, c) + dist(c, next)));
                    }
                }
            }
        }
        swaps.sort(Comparator.comparingDouble(Swap::km));
        return swaps.stream().limit(20).anyMatch(w -> swap(w.at(), w.next(), reason));
    }

    /**
     * 느슨하게 해 달라는 날은 방문 장소(숙소 제외)를 4곳 이하이면서 이전보다 2곳 이상 줄인다 (원래 4곳 이하면 1곳).
     * AI 가 덜 뺐으면 빼면 이동이 가장 많이 주는 볼거리부터 뺀다.
     */
    void relax(Set<Integer> dayNos) {
        for (int dayNo : dayNos) {
            Work w = days.get(dayNo - 1);
            int was = visitsBefore.getOrDefault(w.origin, 0);
            if (was <= 1) {
                continue;
            }
            int target = relaxTarget(was);
            while (visits(w.items).size() > target) {
                ItineraryDraft.Item out = leastMissed(w);
                if (out == null) {
                    warnings.add(dayNo + "일차는 꼭 넣어 달라고 한 곳이 많아 더 줄이지 못했어요");
                    break;
                }
                take(find(out.attractionNo()));
            }
        }
    }

    private static int relaxTarget(int was) {
        return was <= 4 ? was - 1 : Math.min(4, was - 2);
    }

    private ItineraryDraft.Item leastMissed(Work w) {
        List<ItineraryDraft.Item> free = visits(w.items).stream()
                .filter(it -> !it.fixedTime() && before.containsKey(it.attractionNo())
                        && !ItineraryTheme.requested(keepNames, it.name())).toList();
        List<ItineraryDraft.Item> sights = spare(free.stream().filter(it -> typeOf(it) != RESTAURANT).toList());
        List<ItineraryDraft.Item> cafes = free.stream().filter(it -> typeOf(it) == RESTAURANT && !isMeal(it)).toList();
        long allSights = w.items.stream().filter(it -> typeOf(it) != RESTAURANT && typeOf(it) != LODGING).count();
        List<ItineraryDraft.Item> from = allSights > 1 && !sights.isEmpty() ? sights : !cafes.isEmpty() ? cafes : free;
        return from.stream().max(Comparator.comparingDouble(it -> saved(w.items, it))).orElse(null);
    }

    /** 먼저 빼도 되는 볼거리 : 대표 명소가 아닌 곳. 모두 대표 명소면 전부 */
    private List<ItineraryDraft.Item> spare(List<ItineraryDraft.Item> sights) {
        List<ItineraryDraft.Item> plain = sights.stream().filter(it -> !landmark(it)).toList();
        return plain.isEmpty() ? sights : plain;
    }

    private boolean landmark(ItineraryDraft.Item it) {
        return mustSee.contains(it.attractionNo()) || it.name().contains("세계유산");
    }

    private static List<ItineraryDraft.Item> sights(List<ItineraryDraft.Item> items) {
        return items.stream().filter(it -> typeOf(it) != RESTAURANT && typeOf(it) != LODGING).toList();
    }

    /** 그곳을 빼면 줄어드는 이동 거리(km) */
    private double saved(List<ItineraryDraft.Item> items, ItineraryDraft.Item it) {
        int i = items.indexOf(it);
        Candidate prev = i > 0 ? place(items.get(i - 1)) : null;
        Candidate next = i + 1 < items.size() ? place(items.get(i + 1)) : null;
        Candidate me = place(it);
        double km = dist(prev, me) + dist(me, next) - dist(prev, next);
        // 그날의 첫 장소는 빼면 늘 많이 줄지만 하루의 중심인 경우가 많아 덜 고른다
        return i == 0 ? km * 0.3 : km;
    }

    /** 빼 달라는 음식의 식당을 근처 다른 식당으로 바꾼다. 바꿀 곳이 없으면 뺀다 */
    void replaceAvoided(Function<Candidate, List<Candidate>> restaurantsNear) {
        for (Work w : days) {
            for (ItineraryDraft.Item it : List.copyOf(w.items)) {
                if (!FoodAvoid.blocks(avoid, it.name(), typeOf(it))) {
                    continue;
                }
                Candidate here = place(it);
                boolean meal = isMeal(it);
                Candidate next = here == null ? null
                        : java.util.stream.Stream.concat(restaurantsNear.apply(here).stream(), places.values().stream())
                                .filter(c -> c.contentTypeId() == RESTAURANT && fresh(c.attractionNo(), c) != null
                                        && meal != ItineraryRoutePlanner.isDessertOrCafe(c.name())
                                        && dist(here, c) <= REPLACE_KM)
                                .min(Comparator.comparingDouble(c -> dist(here, c))).orElse(null);
                int[] at = find(it.attractionNo());
                if (next == null || !swap(at, next, "빼 달라고 한 음식을 피해 바꾼 근처 식당이에요")) {
                    take(at);
                    warnings.add((at[0] + 1) + "일차 " + it.name() + " 대신 넣을 식당을 찾지 못해 뺐어요");
                }
            }
        }
    }

    /** 먹거리 여행이면 하루에 식사와 간식(음식점·카페)을 3곳 이상 둔다. mayReplace 면 넣을 시간이 없을 때 볼거리와 바꾼다 */
    void ensureFood(Function<Candidate, List<Candidate>> restaurantsNear, boolean mayReplace) {
        for (int d = 0; d < days.size(); d++) {
            if (days.get(d).items.isEmpty() || foodCount(days.get(d).items) >= 3) {
                continue;
            }
            Candidate middle = place(days.get(d).items.get(days.get(d).items.size() / 2));
            List<Candidate> restaurants = java.util.stream.Stream
                    .concat(middle == null ? java.util.stream.Stream.empty() : restaurantsNear.apply(middle).stream(),
                            places.values().stream())
                    .filter(c -> c.contentTypeId() == RESTAURANT).toList();
            while (foodCount(days.get(d).items) < 3) {
                long meals = days.get(d).items.stream().filter(this::isMeal).count();
                List<Candidate> cafes = restaurants.stream()
                        .filter(c -> ItineraryRoutePlanner.isDessertOrCafe(c.name())).toList();
                List<Candidate> proper = restaurants.stream().filter(c -> !cafes.contains(c)).toList();
                String reason = "먹거리 여행에 들르기 좋은 근처 가게예요";
                if (!(meals >= 2 && addTo(d, cafes, "15:00", reason)) && !addTo(d, proper, meals < 2 ? null : "15:00", reason)
                        && !addTo(d, cafes, "15:00", reason)
                        && !(mayReplace && sightToFood(d, proper.isEmpty() ? cafes : proper, reason))) {
                    warnings.add((d + 1) + "일차는 넣을 만한 가게가 적어 먹을 곳이 3곳이 안 돼요");
                    break;
                }
            }
        }
    }

    /** 끼니때에 가장 가까운 볼거리 하나를 근처 가게로 바꾼다. 볼거리는 하루에 한 곳은 남긴다 */
    private boolean sightToFood(int day, List<Candidate> hits, String reason) {
        List<ItineraryDraft.Item> items = days.get(day).items;
        List<ItineraryDraft.Item> sights = items.stream().filter(it -> typeOf(it) != RESTAURANT && typeOf(it) != LODGING).toList();
        if (sights.size() <= 1) {
            return false;
        }
        int want = ItineraryRoutePlanner.minutes(defaultTime(day, hits.isEmpty() ? null : hits.getFirst(), null), 12 * 60);
        ItineraryDraft.Item out = sights.stream()
                .filter(it -> !it.fixedTime() && !ItineraryTheme.requested(keepNames, it.name())
                        && !ItineraryRoutePlanner.isMarket(it.name()))
                .min(Comparator.comparingInt(it -> Math.abs(ItineraryRoutePlanner.minutes(it.time(), 0) - want))).orElse(null);
        return out != null && nearest(hits, List.of(day), out.time()).stream().limit(1)
                .anyMatch(n -> swap(find(out.attractionNo()), n.place(), reason));
    }

    private boolean addTo(int day, List<Candidate> hits, String time, String reason) {
        return nearest(hits, List.of(day), time).stream().filter(n -> n.km() <= 15).limit(5)
                .anyMatch(n -> insert(n.day(),
                        item(n.place(), defaultTime(n.day(), n.place(), time), stayOf(n.place()), reason, false), false));
    }

    private static long foodCount(List<ItineraryDraft.Item> items) {
        return items.stream().filter(it -> typeOf(it) == RESTAURANT).count();
    }

    // ---------- 기간 변경 ----------

    void addDays(int count) {
        for (int i = 0; i < count; i++) {
            days.add(new Work(0, List.of()));
        }
    }

    /** 새로 생긴 날에 방문할 곳이 3곳이 안 되면 채운다. filler 는 쓰지 않은 후보로 짠 하루치 */
    void fillNewDays(Function<Set<Integer>, List<ItineraryDraft.Item>> filler) {
        fillNewDays((d, used) -> filler.apply(used));
    }

    /** 일차(0-based)마다 알맞은 도시 후보로 새 날을 채운다 */
    void fillNewDays(BiFunction<Integer, Set<Integer>, List<ItineraryDraft.Item>> filler) {
        for (int d = 0; d < days.size(); d++) {
            if (days.get(d).origin != 0 || visits(days.get(d).items).size() >= 3) {
                continue;
            }
            Set<Integer> used = days.stream().flatMap(w -> w.items.stream()).map(ItineraryDraft.Item::attractionNo)
                    .collect(Collectors.toSet());
            for (ItineraryDraft.Item it : filler.apply(d, used)) {
                Candidate c = fresh(it.attractionNo());
                if (c != null && visits(days.get(d).items).size() < 5) {
                    insert(d, item(c, it.time(), it.stayMin(), it.reason(), false), false);
                }
            }
        }
    }

    /** 일차 수를 줄인다 : 빼 달라고 한 날이 줄어든 수와 맞으면 그날을, 아니면 뒤에서부터 */
    void dropDays(int keep) {
        int over = days.size() - keep;
        if (over <= 0) {
            return;
        }
        Set<Integer> drop = note.dropped().size() == over ? note.dropped() : Set.of();
        for (int d = days.size(); d >= 1; d--) {
            if (drop.isEmpty() ? d > keep : drop.contains(d)) {
                days.remove(d - 1);
            }
        }
    }

    /** 새로 짠 일정에 손볼 곳이 있는지 : 숙소가 하루 중간에 있거나, 다음 날이 있는데 저녁이나 숙소가 없다 */
    static boolean untidy(List<ItineraryDraft.Day> days) {
        for (int d = 0; d < days.size(); d++) {
            List<ItineraryDraft.Item> items = days.get(d).items();
            boolean stayMidday = items.stream().limit(Math.max(0, items.size() - 1)).anyMatch(it -> typeOf(it) == LODGING);
            boolean noDinner = items.stream().noneMatch(it -> typeOf(it) == RESTAURANT
                    && partOfDay(ItineraryRoutePlanner.minutes(it.time(), -1)) == 2);
            boolean noStay = items.isEmpty() || typeOf(items.getLast()) != LODGING;
            if (stayMidday || d < days.size() - 1 && !items.isEmpty() && (noDinner || noStay)) {
                return true;
            }
        }
        return false;
    }

    /** 새로 짠 일정에서 숙소는 그날의 마지막에만 두고, 다음 날이 있는 날의 빠진 저녁과 숙소를 가까운 곳으로 채운다 */
    void tidy(Function<Candidate, List<Candidate>> restaurantsNear) {
        for (Work w : days) {
            for (ItineraryDraft.Item it : List.copyOf(w.items)) {
                if (typeOf(it) == LODGING && it != w.items.getLast() && !it.fixedTime()
                        && !ItineraryTheme.requested(asked, it.name())) {
                    take(find(it.attractionNo()));
                }
            }
        }
        for (int d = 0; d < days.size() - 1; d++) {
            List<ItineraryDraft.Item> visits = visits(days.get(d).items);
            Candidate last = visits.isEmpty() ? null : place(visits.getLast());
            if (last == null || mealNear(d, "18:00") != null) {
                continue;
            }
            List<Candidate> near = restaurantsNear.apply(last);
            if (near != null) {
                near.forEach(c -> places.putIfAbsent(c.attractionNo(), c));
            }
            addTo(d, near == null ? List.of() : near.stream().filter(DraftEditor::isMeal).toList(), "18:00", "하루를 마치고 들르기 좋은 근처 식당이에요");
        }
        if (days.size() > 1) {
            fixLodging();
        }
    }

    /** 마지막 날에는 숙소를 두지 않고, 그 밖의 날에 숙소가 없으면 가까운 숙소를 넣는다 (기간이 바뀐 때만) */
    void fixLodging() {
        List<ItineraryDraft.Item> last = days.getLast().items;
        if (!last.isEmpty() && typeOf(last.getLast()) == LODGING && !last.getLast().fixedTime()) {
            take(new int[] { days.size() - 1, last.size() - 1 });
        }
        List<Candidate> stays = places.values().stream().filter(c -> c.contentTypeId() == LODGING).toList();
        for (int d = 0; d < days.size() - 1; d++) {
            if (!days.get(d).items.isEmpty() && days.get(d).items.stream().noneMatch(it -> typeOf(it) == LODGING)) {
                String reason = (d + 1) + "일차 일정을 마치고 머물기 좋은 근처 숙소예요";
                if (!addTo(d, stays, "20:30", reason) && maxCityKm < Double.MAX_VALUE) {
                    nearest(stays, List.of(d), "20:30").stream().limit(5)
                            .anyMatch(n -> insert(n.day(), item(n.place(), "20:30", stayOf(n.place()), reason, false), false));
                }
            }
        }
    }

    // ---------- 결과 ----------

    /** 날짜와 번호를 다시 붙인 결과. 손대지 않은 날의 장소는 원래 객체 그대로다 */
    List<ItineraryDraft.Day> result(LocalDate start) {
        List<ItineraryDraft.Day> out = new ArrayList<>();
        for (int d = 0; d < days.size(); d++) {
            List<ItineraryDraft.Item> items = new ArrayList<>();
            for (ItineraryDraft.Item it : days.get(d).items) {
                items.add(it.seq() == items.size() + 1 ? it : it.scheduled(items.size() + 1, it.time()));
            }
            out.add(new ItineraryDraft.Day(d + 1, start == null ? null : start.plusDays(d), null, items));
        }
        return out;
    }

    List<String> warnings() {
        return warnings;
    }

    /** 하루 이동(직선거리 합)이 한도를 넘는 일차 */
    List<Integer> longDays(double limitKm) {
        return longDays(d -> limitKm);
    }

    /** 여러 도시일 때 그날 도시의 이동 한도를 넘는 일차 */
    List<Integer> longDays(List<RegionScope> dayRegions) {
        return longDays(d -> d >= 0 && d < dayRegions.size() ? dayRegions.get(d).dailyLimitKm() : 60.0);
    }

    private List<Integer> longDays(java.util.function.IntToDoubleFunction limitOf) {
        List<Integer> out = new ArrayList<>();
        for (int d = 0; d < days.size(); d++) {
            double km = 0;
            Candidate prev = null;
            for (ItineraryDraft.Item it : days.get(d).items) {
                Candidate here = place(it);
                km += dist(prev, here);
                prev = here == null ? prev : here;
            }
            if (km > limitOf.applyAsDouble(d)) {
                out.add(d + 1);
            }
        }
        return out;
    }

    boolean isNew(int attractionNo) {
        return !before.containsKey(attractionNo);
    }

    /** 기존 초안과 견준 실제 차이 (도구 결과에 적어 답이 사실과 맞게 한다). 달라진 것이 없으면 빈 문자열 */
    String changes() {
        List<String> added = new ArrayList<>();
        List<String> removed = new ArrayList<>();
        List<String> swapped = new ArrayList<>();
        List<String> moved = new ArrayList<>();
        List<String> times = new ArrayList<>();
        List<String> stays = new ArrayList<>();
        List<String> counts = new ArrayList<>();
        Set<Integer> now = new LinkedHashSet<>();
        for (int d = 0; d < days.size(); d++) {
            Work w = days.get(d);
            for (ItineraryDraft.Item it : w.items) {
                now.add(it.attractionNo());
                Spot was = before.get(it.attractionNo());
                if (was == null) {
                    if (!replaced.containsValue(it.attractionNo())) {
                        added.add((d + 1) + "일차 " + it.time() + " " + plain(it.name()));
                    }
                } else if (was.day() != w.origin) {
                    moved.add(plain(it.name()) + " → " + (d + 1) + "일차 " + it.time());
                } else if (!java.util.Objects.equals(was.item().time(), it.time())) {
                    times.add(plain(it.name()) + " " + was.item().time() + "→" + it.time());
                }
                if (was != null && was.item().stayMin() != it.stayMin() && typeOf(it) != LODGING) {
                    stays.add(plain(it.name()) + " " + was.item().stayMin() + "분→" + it.stayMin() + "분");
                }
            }
            int visits = visits(w.items).size();
            if (w.origin != 0 && visits != visitsBefore.get(w.origin)) {
                counts.add((d + 1) + "일차 방문 장소 " + visitsBefore.get(w.origin) + "곳→" + visits + "곳");
            }
        }
        before.forEach((no, was) -> {
            if (now.contains(no)) {
                return;
            }
            Integer next = replaced.get(no);
            if (next != null && now.contains(next)) {
                swapped.add(plain(was.item().name()) + " → " + plain(name(next)));
            } else {
                removed.add(was.day() + "일차 " + plain(was.item().name()));
            }
        });
        List<String> parts = new ArrayList<>();
        part(parts, "더한 곳", added);
        part(parts, "뺀 곳", removed);
        part(parts, "바꾼 곳", swapped);
        part(parts, "옮긴 곳", moved);
        part(parts, "시각이 바뀐 곳", times);
        part(parts, "머무는 시간이 바뀐 곳", stays);
        if (parts.isEmpty()) {
            return "";
        }
        parts.addAll(counts);
        long kept = before.keySet().stream().filter(now::contains).count();
        parts.add("그대로 둔 곳 " + kept + "곳");
        return String.join(" / ", parts);
    }

    private static void part(List<String> parts, String label, List<String> values) {
        if (!values.isEmpty()) {
            parts.add(label + ": " + String.join(", ", values));
        }
    }

    /** 괄호 설명을 뗀 이름 */
    private static String plain(String name) {
        String plain = name.replaceAll("\\s*[(\\[][^)\\]]*[)\\]]", "").trim();
        return plain.isEmpty() ? name : plain;
    }

    private String name(int no) {
        return days.stream().flatMap(d -> d.items.stream()).filter(it -> it.attractionNo() == no)
                .map(ItineraryDraft.Item::name).findFirst().orElse("");
    }

    // ---------- 자리 찾기와 시각 ----------

    private int[] find(Integer no) {
        for (int d = 0; no != null && d < days.size(); d++) {
            for (int i = 0; i < days.get(d).items.size(); i++) {
                if (days.get(d).items.get(i).attractionNo() == no) {
                    return new int[] { d, i };
                }
            }
        }
        return null;
    }

    /** 아직 일정에 없고 빼 달라는 음식도 아닌 후보. 아니면 null */
    private Candidate fresh(Integer no) {
        return no == null ? null : fresh(no, places.get(no));
    }

    private Candidate fresh(int no, Candidate c) {
        return c == null || find(no) != null || FoodAvoid.blocks(avoid, c) ? null : c;
    }

    /** 뺀 자리는 비워 두고 다른 곳의 시각은 그대로 둔다 */
    private void take(int[] at) {
        List<ItineraryDraft.Item> next = new ArrayList<>(days.get(at[0]).items);
        next.remove(at[1]);
        days.get(at[0]).items = next;
    }

    /** 같은 시각·머무는 시간으로 장소만 바꾼다 */
    private boolean swap(int[] at, Candidate next, String reason) {
        ItineraryDraft.Item old = days.get(at[0]).items.get(at[1]);
        List<ItineraryDraft.Item> items = new ArrayList<>(days.get(at[0]).items);
        items.set(at[1], item(next, old.time(), (typeOf(old) == RESTAURANT) == (next.contentTypeId() == RESTAURANT)
                ? old.stayMin() : stayOf(next),
                reason == null || reason.isBlank() ? "요청해서 바꾼 곳이에요" : reason, false));
        if (!commit(at[0], items, at[1])) {
            return false;
        }
        replaced.put(old.attractionNo(), next.attractionNo());
        return true;
    }

    /** 끼울 자리 하나. cost 는 원하는 시각·동선에서 벗어난 정도(분) */
    private record Slot(int index, ItineraryDraft.Item item, int cost) {
    }

    /** 끼운 뒤의 하루. cost 가 작을수록 원래 일정이 덜 흔들린다 */
    private record Plan(int day, List<ItineraryDraft.Item> items, int cost) {
    }

    /**
     * 그날 일정이 가장 적게 흔들리는 자리에 끼운다. 시간이 모자라면 뒤쪽 볼거리에 머무는 시간을 60분까지 줄여 본다.
     * 숙소는 항상 마지막이고, exact 면 말한 시각을 옮기지 않는다. 있던 곳이 maxShift 넘게 밀리면 넣지 않는다.
     * 넣을 자리가 없으면 아무것도 바꾸지 않고 false
     */
    private boolean insert(int day, ItineraryDraft.Item it, boolean exact) {
        return apply(plan(day, it, exact));
    }

    private boolean apply(Plan plan) {
        if (plan == null) {
            return false;
        }
        days.get(plan.day()).items = plan.items();
        return true;
    }

    private Plan plan(int day, ItineraryDraft.Item it, boolean exact) {
        Candidate cand = place(it);
        if (cand == null && it.lat() != null && it.lng() != null) {
            cand = new Candidate(it.attractionNo(), it.name(), typeOf(it), it.lat(), it.lng(), null, null, 0);
        }
        if (tooFar(day, cand)) {
            return null;
        }
        List<ItineraryDraft.Item> items = days.get(day).items;
        List<ItineraryDraft.Item> best = null;
        int bestCost = Integer.MAX_VALUE;
        for (Slot slot : slots(day, items, it, exact)) {
            List<ItineraryDraft.Item> next = new ArrayList<>(items);
            next.add(slot.index(), slot.item());
            List<ItineraryDraft.Item> done = schedule(day, next, slot.index());
            int moved = done == null ? -1 : disturbance(items, done, slot.item(), exact);
            if (moved >= 0 && slot.cost() + moved < bestCost) {
                best = done;
                bestCost = slot.cost() + moved;
            }
        }
        return best == null ? null : new Plan(day, best, bestCost);
    }

    private List<Slot> slots(int day, List<ItineraryDraft.Item> items, ItineraryDraft.Item it, boolean exact) {
        int end = items.size();
        while (end > 0 && typeOf(items.get(end - 1)) == LODGING) {
            end--;
        }
        int floor = minStart(day);
        int time = ItineraryRoutePlanner.minutes(it.time(), -1);
        List<Slot> out = new ArrayList<>();
        if (typeOf(it) == LODGING) {
            return List.of(new Slot(end, it, 0));
        }
        if (!exact && end > 0 && note.lastOfDay()) {
            // "마지막에 카페" : 숙소 앞, 다른 일정을 모두 마친 뒤. 너무 늦으면 넣지 않는다
            int start = end(items.get(end - 1)) + travel(items.get(end - 1), it);
            return start > LATEST_LAST ? List.of() : List.of(new Slot(end, it.scheduled(0, text(start)), 0));
        }
        if (!exact && end > 0 && note.firstOfDay()) {
            int start = Math.max(Math.max(MORNING, floor), ItineraryRoutePlanner.minutes(items.getFirst().time(), DAY_START)
                    - travel(it, items.getFirst()) - it.stayMin());
            return List.of(new Slot(0, it.scheduled(0, text(start)), 0));
        }
        if (!exact && end > 0 && !note.laterInDay() && (time < 0 || ItineraryRoutePlanner.isDessertOrCafe(it.name()))) {
            // 볼거리와 카페는 하루의 첫 장소로도 괜찮다 (먼 곳은 오후 동선에 끼우는 것보다 덜 돌아간다)
            int start = Math.max(Math.max(MORNING, floor), ItineraryRoutePlanner.minutes(items.getFirst().time(), DAY_START)
                    - travel(it, items.getFirst()) - it.stayMin());
            out.add(new Slot(0, it.scheduled(0, text(start)), 30 + detour(items, 0, it)));
        }
        if (time < 0) {
            // 시각을 말하지 않은 볼거리 : 이동이 적게 느는 순서로, 저녁 늦게(19시 이후) 시작하지 않는 자리만
            for (int i = Math.min(1, end); i <= end; i++) {
                int start = i == 0 ? Math.max(DAY_START, floor) : end(items.get(i - 1)) + travel(items.get(i - 1), it);
                if (start <= LATEST_SIGHT) {
                    out.add(new Slot(i, it.scheduled(0, text(start)), detour(items, i, it)));
                }
            }
            return out;
        }
        for (int move : exact ? List.of(0) : List.of(0, -30, 30, -60, 60)) {
            int wish = time + move;
            int i = 0;
            while (i < end && ItineraryRoutePlanner.minutes(items.get(i).time(), -1) < wish) {
                i++;
            }
            ItineraryDraft.Item placed = exact ? it : fit(day, items, i, it, wish);
            out.add(new Slot(i, placed, Math.abs(ItineraryRoutePlanner.minutes(placed.time(), wish) - time)
                    + detour(items, i, it)));
        }
        return out;
    }

    /** 끼웠을 때 늘어나는 이동 시간(분) */
    private int detour(List<ItineraryDraft.Item> items, int i, ItineraryDraft.Item it) {
        int before = i == 0 ? 0 : travel(items.get(i - 1), it);
        int after = i == items.size() ? 0 : travel(it, items.get(i));
        return before + after - (i == 0 || i == items.size() ? 0 : travel(items.get(i - 1), items.get(i)));
    }

    /** 기존 장소의 시각이 밀린 정도와 새 장소가 원하는 시각에서 벗어난 정도(분 합계). 너무 많이 밀리면 -1 */
    private int disturbance(List<ItineraryDraft.Item> was, List<ItineraryDraft.Item> now, ItineraryDraft.Item added,
            boolean exact) {
        int sum = 0;
        for (ItineraryDraft.Item it : now) {
            if (typeOf(it) == LODGING) {
                continue; // 숙소는 하루의 마지막이라 늦어져도 다른 일정이 흔들리지 않는다
            }
            ItineraryDraft.Item old = it.attractionNo() == added.attractionNo() ? added
                    : was.stream().filter(w -> w.attractionNo() == it.attractionNo()).findFirst().orElse(it);
            int moved = Math.abs(ItineraryRoutePlanner.minutes(it.time(), 0) - ItineraryRoutePlanner.minutes(old.time(), 0));
            if (!exact && moved > maxShift) {
                return -1;
            }
            sum += moved + Math.abs(old.stayMin() - it.stayMin());
        }
        return sum;
    }

    /** 앞뒤 사이 빈 시간에 들어가면 뒤 시각이 밀리지 않게 90분 안에서 시각을 맞춘다 */
    private ItineraryDraft.Item fit(int day, List<ItineraryDraft.Item> items, int index, ItineraryDraft.Item it, int time) {
        int low = index == 0 ? minStart(day) : end(items.get(index - 1)) + travel(items.get(index - 1), it);
        int high = index == items.size() ? DAY_END - it.stayMin()
                : ItineraryRoutePlanner.minutes(items.get(index).time(), DAY_END) - travel(it, items.get(index)) - it.stayMin();
        int fitted = Math.max(low, Math.min(high, time));
        return low <= high && Math.abs(fitted - time) <= 90 ? it.scheduled(0, text(fitted)) : it;
    }

    private boolean commit(int day, List<ItineraryDraft.Item> items, int from) {
        List<ItineraryDraft.Item> scheduled = schedule(day, items, from);
        if (scheduled == null) {
            return false;
        }
        days.get(day).items = scheduled;
        return true;
    }

    /** 하루에 다 들어가지 않으면 from 뒤의 볼거리를 하나씩 60분으로 줄여 가며 맞춰 본다. 그래도 안 되면 null */
    private List<ItineraryDraft.Item> schedule(int day, List<ItineraryDraft.Item> order, int from) {
        List<ItineraryDraft.Item> seq = new ArrayList<>(order);
        List<ItineraryDraft.Item> done = schedule(day, seq);
        for (int i = from; done == null && i < seq.size(); i++) {
            ItineraryDraft.Item it = seq.get(i);
            if (it.stayMin() > SHORT_STAY && !it.fixedTime() && typeOf(it) != RESTAURANT && typeOf(it) != LODGING) {
                seq.set(i, copy(it, it.time(), SHORT_STAY, false));
                done = schedule(day, seq);
            }
        }
        return done;
    }

    /** 앞 일정과 겹치는 곳만 뒤로 민다. 고정 시각과 부딪히면 앞의 곳을 고정 방문 뒤로 보낸다. 하루를 넘기면 null */
    private List<ItineraryDraft.Item> schedule(int day, List<ItineraryDraft.Item> order) {
        int floor = minStart(day);
        List<ItineraryDraft.Item> seq = new ArrayList<>(order);
        for (int tries = 0; tries <= order.size() * order.size(); tries++) {
            List<ItineraryDraft.Item> out = new ArrayList<>();
            int conflict = -1;
            for (int i = 0; i < seq.size() && conflict < 0; i++) {
                ItineraryDraft.Item it = seq.get(i);
                int own = ItineraryRoutePlanner.minutes(it.time(), -1);
                int earliest = i == 0 ? floor : end(out.getLast()) + gap(out.getLast(), it);
                int start = own < 0 ? (i == 0 ? Math.max(DAY_START, floor) : earliest) : Math.max(own, earliest);
                if (it.fixedTime() && own >= 0 && start > own) {
                    if (i > 0 && !seq.get(i - 1).fixedTime()) {
                        conflict = i;
                        break;
                    }
                    return null;
                }
                int stay = it.stayMin();
                if (start != own || !before.containsKey(it.attractionNo())) {
                    if (typeOf(it) == LODGING && start <= LATEST_LODGING) {
                        stay = Math.min(stay, DAY_END - start); // 숙소는 그날 마지막이라 도착만 하면 된다
                    } else if (start + stay > DAY_END) {
                        return null;
                    }
                }
                out.add(start == own && stay == it.stayMin() ? it : copy(it, text(start), stay, it.fixedTime()));
            }
            if (conflict < 0) {
                return out;
            }
            Collections.swap(seq, conflict - 1, conflict);
        }
        return null;
    }

    private int minStart(int day) {
        return openFromByDay.getOrDefault(day, 0);
    }

    private boolean tooFar(int day, Candidate c) {
        if (maxCityKm == Double.MAX_VALUE || c == null || day < 0 || day >= days.size()) {
            return false;
        }
        List<ItineraryDraft.Item> items = days.get(day).items;
        if (items.isEmpty()) {
            return false;
        }
        double minKm = items.stream().map(this::place).filter(java.util.Objects::nonNull)
                .mapToDouble(p -> dist(p, c)).min().orElse(0);
        return minKm > maxCityKm;
    }

    /** 두 곳 사이에 비워 둘 시간. 기존 초안에서 바로 이어지던 두 곳은 원래 간격이 이동 시간보다 짧아도 그대로 인정한다 */
    private int gap(ItineraryDraft.Item prev, ItineraryDraft.Item next) {
        int travel = travel(prev, next);
        Spot a = before.get(prev.attractionNo());
        Spot b = before.get(next.attractionNo());
        return a != null && b != null && a.day() == b.day() && b.index() == a.index() + 1 && a.start() >= 0
                ? Math.min(travel, b.start() - a.end()) : travel;
    }

    private int travel(ItineraryDraft.Item from, ItineraryDraft.Item to) {
        Candidate a = place(from);
        Candidate b = place(to);
        return a == null || b == null ? 15 : ItineraryRoutePlanner.travelMinutes(a, b, transport);
    }

    private static int end(ItineraryDraft.Item it) {
        return ItineraryRoutePlanner.minutes(it.time(), DAY_START) + it.stayMin();
    }

    // ---------- 거리와 종류 ----------

    private List<Integer> eligible() {
        List<Integer> out = new ArrayList<>();
        for (int d = 0; d < days.size(); d++) {
            if (note.allows(d + 1) && !days.get(d).items.isEmpty()) {
                out.add(d);
            }
        }
        return out;
    }

    /** 고른 날들의 동선에서 가까운 순. 아직 일정에 없는 곳만 */
    private List<Near> nearest(List<Candidate> hits, List<Integer> dayIndexes, String time) {
        List<Near> out = new ArrayList<>();
        for (Candidate c : hits) {
            if (fresh(c.attractionNo(), c) == null) {
                continue;
            }
            for (int d : dayIndexes) {
                if (!tooFar(d, c)) {
                    out.add(new Near(d, c, km(d, c, time)));
                }
            }
        }
        out.sort(Comparator.comparingDouble(Near::km));
        return out;
    }

    /** 그날 동선과의 거리 : 시각이 있으면 그 시각 바로 앞뒤 방문지, 없으면 그날 모든 방문지 중 가장 가까운 것 */
    private double km(int day, Candidate c, String time) {
        List<ItineraryDraft.Item> items = days.get(day).items;
        int at = ItineraryRoutePlanner.minutes(time, -1);
        if (at >= 0 && !items.isEmpty()) {
            int i = 0;
            while (i < items.size() && ItineraryRoutePlanner.minutes(items.get(i).time(), 0) < at) {
                i++;
            }
            items = items.subList(Math.max(0, i - 1), Math.min(items.size(), i + 1));
        }
        return items.stream().map(this::place).filter(p -> p != null).mapToDouble(p -> dist(p, c)).min().orElse(0);
    }

    private String defaultTime(int day, Candidate c, String wanted) {
        if (note.lastOfDay()) {
            return days.get(day).items.stream().filter(it -> typeOf(it) != LODGING).reduce((a, b) -> b)
                    .map(it -> text(Math.min(LATEST_LAST, end(it)))).orElse("18:00");
        }
        if (note.firstOfDay()) {
            return text(Math.max(MORNING, minStart(day)));
        }
        if (wanted != null) {
            return wanted;
        }
        if (c == null) {
            return null;
        }
        if (c.contentTypeId() == LODGING) {
            return "20:30";
        }
        if (c.contentTypeId() != RESTAURANT) {
            return null;
        }
        if (ItineraryRoutePlanner.isDessertOrCafe(c.name())) {
            return "15:00";
        }
        boolean lunch = days.get(day).items.stream().filter(this::isMeal)
                .mapToInt(it -> ItineraryRoutePlanner.minutes(it.time(), 0)).anyMatch(m -> m >= 11 * 60 && m < 15 * 60);
        return lunch ? "18:00" : "12:00";
    }

    private static int stayOf(Candidate c) {
        return c.contentTypeId() == RESTAURANT || c.contentTypeId() == LODGING ? 60 : 90;
    }

    private static ItineraryDraft.Item item(Candidate c, String time, int stay, String reason, boolean fixed) {
        return new ItineraryDraft.Item(0, c.attractionNo(), c.name(), ContentTypeLabel.of(c.contentTypeId()), time, stay,
                reason, null, c.lat(), c.lng(), fixed);
    }

    private static ItineraryDraft.Item copy(ItineraryDraft.Item it, String time, int stay, boolean fixed) {
        return new ItineraryDraft.Item(it.seq(), it.attractionNo(), it.name(), it.contentType(), time, stay, it.reason(),
                it.indoorAlt(), it.lat(), it.lng(), fixed);
    }

    private static List<ItineraryDraft.Item> visits(List<ItineraryDraft.Item> items) {
        return items.stream().filter(it -> typeOf(it) != LODGING).toList();
    }

    private static boolean isMeal(Candidate c) {
        return c.contentTypeId() == RESTAURANT && !ItineraryRoutePlanner.isDessertOrCafe(c.name());
    }

    private boolean isMeal(ItineraryDraft.Item it) {
        return typeOf(it) == RESTAURANT && !ItineraryRoutePlanner.isDessertOrCafe(it.name());
    }

    /** 초안에 저장된 유형 이름 → 번호 (식당·숙소만 구별하면 된다) */
    static int typeOf(ItineraryDraft.Item it) {
        return "음식점".equals(it.contentType()) ? RESTAURANT : "숙박".equals(it.contentType()) ? LODGING : 12;
    }

    private Candidate place(ItineraryDraft.Item it) {
        return places.get(it.attractionNo());
    }

    private static double dist(Candidate a, Candidate b) {
        return a == null || b == null ? 0 : GeoUtil.km(a.lat(), a.lng(), b.lat(), b.lng());
    }

    private static boolean valid(String time) {
        return ItineraryRoutePlanner.minutes(time, -1) >= 0;
    }

    private static String text(int minutes) {
        return LocalTime.ofSecondOfDay(Math.min(Math.max(minutes, 0), DAY_END - 1) * 60L).format(TIME);
    }
}
