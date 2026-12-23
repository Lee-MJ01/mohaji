package com.ssafy.bu0305.ai.itinerary;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.itinerary.CandidatePool.Candidate;
import com.ssafy.bu0305.ai.itinerary.DraftValidator.Validation;
import com.ssafy.bu0305.ai.itinerary.IssueJudge.JudgedIssue;
import com.ssafy.bu0305.ai.itinerary.ItineraryDraft.Move;
import com.ssafy.bu0305.ai.itinerary.ItineraryRoutePlanner.Routed;
import com.ssafy.bu0305.util.GeoUtil;

import jakarta.annotation.PreDestroy;

/**
 * 한 도시·여러 도시 일정 짜기를 담당한다.
 * 여러 도시면 서로 다른 도시(시도+구군)마다 한 번씩 동시에 짜서(최대 3개) 실제 날짜·이동편에 맞춰 합친다.
 */
@Component
public class MultiCityPlanner {

    private static final int MIN_PER_DAY = 3;
    private static final int RESTAURANT = 39;
    private static final int LODGING = 32;
    private static final int NOON = 12 * 60;
    private static final int LATE_LUNCH = 13 * 60 + 30;
    private static final int DINNER = 18 * 60;
    private static final int LATEST_DINNER = 19 * 60 + 30;
    private static final int LODGING_FLOOR = 20 * 60 + 30;
    private static final int LATEST_LODGING = 23 * 60 + 30;
    private static final int DAY_END = 24 * 60;
    private static final double MULTI_CITY_MAX_KM = 60.0;
    private static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("HH:mm");
    private static final Pattern NOT_FOUND = Pattern.compile("^'(.+)'은\\(는\\) 여행지 자료에서 찾지 못했어요$");
    private static final Pattern RAIL_SAID = Pattern.compile("기차|열차|KTX|ktx|SRT|srt|철도");

    /** 한 도시 실행 결과 */
    record CityRun(List<ItineraryDraft.Day> days, CandidatePool pool, List<ItineraryDraft.Issue> issues,
            List<WantFinder.Found> wants, List<String> missing, List<String> own, List<String> notes, boolean simple) {
    }

    /** 여러 도시 최종 결과 */
    record Planned(ItineraryDraft.Region region, String title, String mode, List<ItineraryDraft.Day> days,
            List<ItineraryDraft.Issue> issues, List<String> warnings, List<String> keepNames,
            List<ItineraryDraft.Region> dayRegions, List<Move> moves) {
    }

    private record CityKey(int sidoCode, Integer gugunCode, List<Integer> gugunCodes) {
        static CityKey of(RegionScope s) {
            return new CityKey(s.sidoCode(), s.gugunCode(), s.gugunCodes());
        }
    }

    private record CityGroup(RegionScope scope, List<Integer> dayNos) {
    }

    private record GroupOutcome(CityGroup group, Map<Integer, ItineraryDraft.Day> daysByGlobalNo, CandidatePool pool,
            Map<LocalDate, ItineraryDraft.Weather> actualWeather, List<ItineraryDraft.Issue> issues,
            List<WantFinder.Found> wants, List<String> missing, List<String> own, List<String> notes, boolean simple) {
    }

    private final CandidateCollector collector;
    private final IssueJudge judge;
    private final ItineraryComposer composer;
    private final SimpleComposer simpleComposer;
    private final ItineraryRoutePlanner routePlanner;
    private final DraftValidator validator;
    private final CityTransit cityTransit;
    private final Executor executor;
    private final ExecutorService ownedPool;

    @Autowired
    public MultiCityPlanner(CandidateCollector collector, IssueJudge judge, ItineraryComposer composer,
            SimpleComposer simpleComposer, ItineraryRoutePlanner routePlanner, DraftValidator validator,
            CityTransit cityTransit) {
        this(collector, judge, composer, simpleComposer, routePlanner, validator, cityTransit, newPool(), true);
    }

    /** 테스트용 생성자 (실행기 지정) */
    MultiCityPlanner(CandidateCollector collector, IssueJudge judge, ItineraryComposer composer,
            SimpleComposer simpleComposer, ItineraryRoutePlanner routePlanner, DraftValidator validator,
            CityTransit cityTransit, Executor executor) {
        this(collector, judge, composer, simpleComposer, routePlanner, validator, cityTransit, executor, false);
    }

    private MultiCityPlanner(CandidateCollector collector, IssueJudge judge, ItineraryComposer composer,
            SimpleComposer simpleComposer, ItineraryRoutePlanner routePlanner, DraftValidator validator,
            CityTransit cityTransit, Executor executor, boolean owned) {
        this.collector = collector;
        this.judge = judge;
        this.composer = composer;
        this.simpleComposer = simpleComposer;
        this.routePlanner = routePlanner;
        this.validator = validator;
        this.cityTransit = cityTransit;
        this.executor = executor;
        this.ownedPool = owned ? (ExecutorService) executor : null;
    }

    private static ExecutorService newPool() {
        AtomicInteger n = new AtomicInteger();
        return Executors.newFixedThreadPool(3, r -> {
            Thread t = new Thread(r, "multi-city-planner-" + n.incrementAndGet());
            t.setDaemon(true);
            return t;
        });
    }

    @PreDestroy
    void shutdown() {
        if (ownedPool != null) {
            ownedPool.shutdown();
        }
    }

    // ---------- 한 도시 공통 경로 (기존 동작 유지) ----------

    CityRun planSingleCity(NormalizedRequest req, List<Integer> baseNos, List<Integer> removed, ItineraryDraft base,
            String again, StepListener steps) {
        int dayCount = (int) ChronoUnit.DAYS.between(req.start(), req.end()) + 1;
        CandidatePool pool = collector.collect(req, baseNos, steps).without(removed, req.places());

        List<JudgedIssue> judged = judgeOrEmpty(req, pool);
        steps.step("통제·행사 소식을 확인했어요");

        List<String> own = new ArrayList<>();
        List<WantFinder.Found> wants = List.of();
        try {
            wants = findWants(req);
            pool = pool.withWants(pickWants(wants, req));
        } catch (AiStepException e) {
            own.add("부탁한 종류의 장소를 지금은 찾지 못했어요");
        }

        steps.step("동선을 짜고 있어요");
        boolean simple = false;
        List<ItineraryDraft.Day> days;
        List<String> missing = List.of();
        try {
            ItineraryComposer.Composed composed = composer.compose(req, pool, judged, base, again);
            days = composed.days();
            missing = composed.missing();
        } catch (AiStepException e) {
            simple = true;
            days = simpleComposer.compose(req, pool);
            own.add("간단 모드로 만들었어요");
        }
        Routed routed = routePlanner.plan(days, req, pool, judged, ItineraryPipeline.removedNosOf(base, days));
        Validation v = validator.validate(routed.days(), judged, routed.pool(), req.region());

        String reason = simple ? null : retryReason(v, routed.pool(), req.region());
        if (reason != null) {
            try {
                ItineraryComposer.Composed retried = composer.compose(req, pool, judged, base, reason);
                routed = routePlanner.plan(retried.days(), req, pool, judged,
                        ItineraryPipeline.removedNosOf(base, retried.days()));
                v = validator.validate(routed.days(), judged, routed.pool(), req.region());
                missing = retried.missing();
            } catch (AiStepException e) {
                // 첫 결과를 그대로 쓴다
            }
        }
        own.addAll(routed.warnings());
        if (v.overLimitDay() != null) {
            own.add(v.overLimitDay() + "일차 이동이 길어요");
        }
        steps.step("일정을 점검했어요");

        boolean few = v.days().size() < dayCount || v.days().stream().anyMatch(d -> d.items().size() < MIN_PER_DAY);
        if (few) {
            own.add("후보가 적어 일정이 짧아요");
        }

        List<ItineraryDraft.Day> checked = v.days();
        if (!wants.isEmpty() || req.region().multi() || ItineraryTheme.foodie(req.style())
                || DraftEditor.untidy(checked)) {
            checked = ensureRequested(checked, routed.pool(), req, wants, own, Map.of(), true);
        }
        List<ItineraryDraft.Day> finalDays = IndoorAltPicker.repick(checked, routed.pool());
        return new CityRun(finalDays, routed.pool(), v.issues(), wants, missing, own, pool.notes(), simple);
    }

    // ---------- 여러 도시 새 일정 (U4) ----------

    public Planned plan(NormalizedRequest req, List<Integer> removed, StepListener steps, String said) {
        StepListener syncSteps = sync(steps);
        List<RegionScope> dayRegions = req.dayRegions();
        int dayCount = dayRegions.size();
        String rName = routeName(dayRegions);
        String title = titleOf(rName, dayCount);
        syncSteps.step(title + "로 정리했어요");

        syncSteps.step("도시 사이 이동편을 찾고 있어요");
        List<Move> moves = findMoves(dayRegions, req, said);
        Map<Integer, Move> moveByDay = new HashMap<>();
        moves.forEach(m -> moveByDay.put(m.dayNo(), m));

        List<CityGroup> groups = groupByCity(dayRegions);
        List<GroupOutcome> outcomes = runGroups(groups, dayRegions, req, moveByDay, removed, syncSteps);

        return assemble(req, dayRegions, rName, title, moves, moveByDay, outcomes, Map.of(), null, List.of(), syncSteps);
    }

    // ---------- 여러 도시 일부 일차만 변경 (U5) ----------

    Planned replanChangedDays(NormalizedRequest req, ItineraryDraft base, List<RegionScope> baseScopes,
            List<RegionScope> newScopes, List<Integer> removed, StepListener steps, String said) {
        StepListener syncSteps = sync(steps);
        int dayCount = newScopes.size();
        boolean stillMulti = newScopes.stream().map(RegionScope::sidoCode).distinct().count() >= 2;
        String rName = stillMulti ? routeName(newScopes) : newScopes.getFirst().name();
        String title = titleOf(rName, dayCount);
        syncSteps.step(title + " 일정을 고칠게요");

        List<Move> moves = stillMulti ? resolveMoves(newScopes, req, base, baseScopes, said) : List.of();
        Map<Integer, Move> moveByDay = new HashMap<>();
        moves.forEach(m -> moveByDay.put(m.dayNo(), m));
        Map<Integer, Move> oldMoveByDay = new HashMap<>();
        if (base.moves() != null) {
            base.moves().forEach(m -> oldMoveByDay.put(m.dayNo(), m));
        }

        // 도시가 그대로인 날은 기존 장소를 모두 남기고, 바뀐 날만 새로 짠다
        Map<Integer, ItineraryDraft.Day> keptDays = new LinkedHashMap<>();
        List<Integer> changedDayNos = new ArrayList<>();
        Set<Integer> usedInKept = new LinkedHashSet<>(removed == null ? List.of() : removed);
        for (int i = 0; i < dayCount; i++) {
            int dayNo = i + 1;
            if (i < baseScopes.size() && i < base.days().size() && baseScopes.get(i).sameArea(newScopes.get(i))) {
                ItineraryDraft.Day oldDay = base.days().get(i);
                keptDays.put(dayNo, oldDay);
                if (oldDay.items() != null) {
                    oldDay.items().forEach(it -> usedInKept.add(it.attractionNo()));
                }
            } else {
                changedDayNos.add(dayNo);
            }
        }

        List<CityGroup> changedGroups = groupSelectedDays(newScopes, changedDayNos);
        List<GroupOutcome> outcomes = changedGroups.isEmpty() ? List.of()
                : runGroups(changedGroups, newScopes, req, moveByDay, List.copyOf(usedInKept), syncSteps);

        // 유지한 날 중 마지막 날이 아닌데 숙소나 저녁이 비어 있으면 그 도시 후보도 모아 둔다
        List<CandidatePool> extraPools = new ArrayList<>();
        Set<CityKey> alreadyCollected = new HashSet<>();
        changedGroups.forEach(g -> alreadyCollected.add(CityKey.of(g.scope())));
        for (var e : keptDays.entrySet()) {
            int dayNo = e.getKey();
            if (dayNo >= dayCount) {
                continue;
            }
            List<ItineraryDraft.Item> items = e.getValue().items() == null ? List.of() : e.getValue().items();
            boolean hasLodging = items.stream().anyMatch(it -> DraftEditor.typeOf(it) == LODGING);
            if (!hasLodging) {
                RegionScope scope = newScopes.get(dayNo - 1);
                if (alreadyCollected.add(CityKey.of(scope))) {
                    extraPools.add(collector.collect(cityCollectRequest(req, scope, List.of()), List.of(), syncSteps));
                }
            }
        }

        // 유지한 날이 새로 이동하는 날이 되었으면 openFrom 에 맞춰 민다
        Map<Integer, Candidate> keptByNo = new HashMap<>();
        keptDays.values().forEach(d -> d.items().forEach(it -> {
            if (it.lat() != null && it.lng() != null) {
                keptByNo.put(it.attractionNo(), new Candidate(it.attractionNo(), it.name(),
                        DraftEditor.typeOf(it), it.lat(), it.lng(), null, null, 0));
            }
        }));
        Map<Integer, ItineraryDraft.Day> shiftedKept = new LinkedHashMap<>();
        List<String> keepRequested = new ArrayList<>(req.places() == null ? List.of() : req.places());
        if (base.places() != null) {
            keepRequested.addAll(base.places());
        }
        for (var e : keptDays.entrySet()) {
            int dayNo = e.getKey();
            ItineraryDraft.Day d = e.getValue();
            Move nowMove = moveByDay.get(dayNo);
            Move wasMove = oldMoveByDay.get(dayNo);
            List<ItineraryDraft.Item> items = d.items() == null ? List.of() : d.items();
            if (nowMove != null && (wasMove == null || firstBefore(items, nowMove.openFrom()))) {
                items = shiftAfterArrival(items, nowMove.openFrom(), keptByNo, req.transport(), keepRequested);
            }
            LocalDate date = req.undated() ? null : req.start().plusDays(dayNo - 1L);
            ItineraryDraft.Weather weather = date == null ? null
                    : base.days().stream().filter(b -> date.equals(b.date())).map(ItineraryDraft.Day::weather)
                            .filter(Objects::nonNull).findFirst().orElse(null);
            shiftedKept.put(dayNo, new ItineraryDraft.Day(dayNo, date, weather, items));
        }

        return assemble(req, newScopes, rName, title, stillMulti ? moves : null, moveByDay, outcomes, shiftedKept,
                base, extraPools, syncSteps);
    }

    /** 여러 도시 편집용: 이웃한 도시가 그대로이고 날짜·이동수단이 같으면 기존 이동편을 재사용한다 */
    List<Move> resolveMoves(List<RegionScope> newScopes, NormalizedRequest req, ItineraryDraft base,
            List<RegionScope> baseScopes, String said) {
        boolean sameTripCond = base != null && base.moves() != null && !base.moves().isEmpty()
                && base.undated() == req.undated()
                && Objects.equals(base.transport(), req.transport())
                && !busOrRailChanged(base, said);

        Map<Integer, Move> reused = new HashMap<>();
        List<CityTransit.Query> toFind = new ArrayList<>();
        for (int dayNo = 2; dayNo <= newScopes.size(); dayNo++) {
            RegionScope from = newScopes.get(dayNo - 2);
            RegionScope to = newScopes.get(dayNo - 1);
            if (!needsMove(from, to)) {
                continue;
            }
            LocalDate moveDate = req.undated() ? null : req.start().plusDays(dayNo - 1L);
            Move match = sameTripCond ? findReusableMove(base, baseScopes, from, to, moveDate, dayNo) : null;
            if (match != null) {
                reused.put(dayNo, match);
            } else {
                toFind.add(new CityTransit.Query(dayNo, from, to, moveDate, req.transport(), said));
            }
        }
        Map<Integer, Move> fetched = new HashMap<>();
        if (!toFind.isEmpty()) {
            cityTransit.findAll(toFind).forEach(m -> fetched.put(m.dayNo(), m));
        }
        List<Move> result = new ArrayList<>();
        for (int dayNo = 2; dayNo <= newScopes.size(); dayNo++) {
            Move m = reused.containsKey(dayNo) ? reused.get(dayNo) : fetched.get(dayNo);
            if (m != null) {
                result.add(m);
            }
        }
        return result;
    }

    /** 여러 도시 편집에서 후보를 도시별로 모아 합친다 (실제 날짜 날씨 포함) */
    CandidatePool collectMultiPool(NormalizedRequest req, List<RegionScope> dayRegions, ItineraryDraft base,
            StepListener steps) {
        StepListener syncSteps = sync(steps);
        List<CityGroup> groups = groupByCity(dayRegions);
        Map<Integer, List<Integer>> baseNosByDay = new HashMap<>();
        if (base != null && base.days() != null) {
            for (ItineraryDraft.Day d : base.days()) {
                baseNosByDay.put(d.dayNo(),
                        d.items() == null ? List.of() : d.items().stream().map(ItineraryDraft.Item::attractionNo).toList());
            }
        }
        List<CompletableFuture<CandidatePool>> futures = groups.stream().map(g -> CompletableFuture.supplyAsync(() -> {
            List<Integer> nos = g.dayNos().stream()
                    .flatMap(d -> baseNosByDay.getOrDefault(d, List.of()).stream()).distinct().toList();
            NormalizedRequest collectReq = cityCollectRequest(req, g.scope(), wantsForCity(req.wants(), g.scope(), dayRegions));
            CandidatePool p = collector.collect(collectReq, nos, syncSteps);
            Map<LocalDate, ItineraryDraft.Weather> w = filterWeather(p.weather(), req, g.dayNos());
            return new CandidatePool(p.attractions(), p.hotplaces(), p.reviews(), w, p.news(), p.notes(), p.wants());
        }, executor)).toList();

        List<CandidatePool> pools = futures.stream().map(CompletableFuture::join).toList();
        return mergePools(pools, req.places());
    }

    /** 여러 도시 편집 시 위치와 가장 가까운 도시의 범위를 고른다 */
    RegionScope closestScope(List<RegionScope> dayRegions, Candidate here, CandidatePool pool) {
        List<RegionScope> distinct = distinctScopes(dayRegions);
        if (distinct.isEmpty()) {
            return null;
        }
        if (here == null) {
            return distinct.getFirst();
        }
        return distinct.stream()
                .min(Comparator.comparingDouble(s -> {
                    double[] xy = cityTransit != null ? cityTransit.coords(s) : new double[] { 36.3504, 127.3845 };
                    return GeoUtil.km(here.lat(), here.lng(), xy[0], xy[1]);
                }))
                .orElse(distinct.getFirst());
    }

    // ---------- 도시별 병렬 실행 & 합치기 ----------

    private List<GroupOutcome> runGroups(List<CityGroup> groups, List<RegionScope> allDayRegions,
            NormalizedRequest fullReq, Map<Integer, Move> moveByDay, List<Integer> removed, StepListener syncSteps) {
        List<CompletableFuture<GroupOutcome>> futures = groups.stream()
                .map(g -> CompletableFuture.supplyAsync(
                        () -> planCityGroup(g, allDayRegions, fullReq, moveByDay, removed, syncSteps), executor))
                .toList();
        return futures.stream().map(CompletableFuture::join).toList();
    }

    private GroupOutcome planCityGroup(CityGroup group, List<RegionScope> allDayRegions, NormalizedRequest fullReq,
            Map<Integer, Move> moveByDay, List<Integer> removed, StepListener syncSteps) {
        RegionScope scope = group.scope();
        List<Integer> dayNos = group.dayNos();
        int k = dayNos.size();
        List<String> cityWants = wantsForCity(fullReq.wants(), scope, allDayRegions);

        // 날씨는 전체 기간으로 모은 뒤 이 도시의 실제 날짜만 남긴다
        NormalizedRequest collectReq = cityCollectRequest(fullReq, scope, cityWants);
        CandidatePool rawPool = collector.collect(collectReq, List.of(), syncSteps).without(removed, fullReq.places());
        Map<LocalDate, ItineraryDraft.Weather> actualWeather = filterWeather(rawPool.weather(), fullReq, dayNos);
        CandidatePool judgePool = new CandidatePool(rawPool.attractions(), rawPool.hotplaces(), rawPool.reviews(),
                actualWeather, rawPool.news(), rawPool.notes(), rawPool.wants());

        List<JudgedIssue> judged = judgeOrEmpty(collectReq, judgePool);

        List<String> own = new ArrayList<>();
        List<WantFinder.Found> wants = List.of();
        LocalDate subStart = fullReq.undated() ? fullReq.start() : fullReq.start().plusDays(dayNos.getFirst() - 1L);
        LocalDate subEnd = subStart.plusDays(k - 1L);
        String cityNote = arrivalNote(fullReq.refineNote(), dayNos, moveByDay);
        NormalizedRequest subReq = new NormalizedRequest(scope, subStart, subEnd, fullReq.people(),
                fullReq.companions(), fullReq.style(), List.of(), null, cityNote, fullReq.places(), fullReq.undated(),
                fullReq.transport(), cityWants, fullReq.avoid(), List.of());

        Map<LocalDate, ItineraryDraft.Weather> mappedWeather = remapWeather(actualWeather, fullReq, dayNos, subStart);
        CandidatePool composePool = new CandidatePool(rawPool.attractions(), rawPool.hotplaces(), rawPool.reviews(),
                mappedWeather, rawPool.news(), rawPool.notes(), rawPool.wants());
        try {
            wants = findWants(subReq);
            composePool = composePool.withWants(pickWants(wants, subReq));
        } catch (AiStepException e) {
            own.add("부탁한 종류의 장소를 지금은 찾지 못했어요");
        }

        syncSteps.step(scope.name() + " 일정을 짜고 있어요");
        boolean simple = false;
        List<ItineraryDraft.Day> days;
        List<String> missing = List.of();
        try {
            ItineraryComposer.Composed composed = composer.compose(subReq, composePool, judged, null, null);
            days = composed.days();
            missing = composed.missing();
        } catch (AiStepException e) {
            simple = true;
            days = simpleComposer.compose(subReq, composePool);
            own.add(scope.name() + " 일정은 간단 모드로 만들었어요");
        }

        Routed routed = routePlanner.plan(days, subReq, composePool, judged, Set.of());
        Validation v = validator.validate(routed.days(), judged, routed.pool(), scope);

        String reason = simple ? null : retryReason(v, routed.pool(), scope);
        if (reason != null) {
            try {
                ItineraryComposer.Composed retried = composer.compose(subReq, composePool, judged, null, reason);
                routed = routePlanner.plan(retried.days(), subReq, composePool, judged, Set.of());
                v = validator.validate(routed.days(), judged, routed.pool(), scope);
                missing = retried.missing();
            } catch (AiStepException e) {
                // 첫 결과를 그대로 쓴다
            }
        }
        own.addAll(remapDayWarnings(routed.warnings(), dayNos));

        Map<Integer, Candidate> byNo = new HashMap<>();
        if (routed.pool() != null && routed.pool().attractions() != null) {
            routed.pool().attractions().forEach(c -> byNo.put(c.attractionNo(), c));
        }

        // 이동하는 날은 openFrom 이후에 시작하도록 코드로 맞춘다
        Map<Integer, Integer> localOpenFrom = new HashMap<>();
        List<ItineraryDraft.Day> adjusted = new ArrayList<>();
        for (int i = 0; i < v.days().size() && i < k; i++) {
            ItineraryDraft.Day d = v.days().get(i);
            int globalDay = dayNos.get(i);
            Move m = moveByDay.get(globalDay);
            List<ItineraryDraft.Item> items = d.items();
            if (m != null) {
                localOpenFrom.put(i, m.openFrom());
                items = shiftAfterArrival(items, m.openFrom(), byNo, fullReq.transport(), fullReq.places());
            }
            adjusted.add(new ItineraryDraft.Day(d.dayNo(), d.date(), d.weather(), items));
        }

        // 도시 안 부탁한 종류·여러 구군·먹거리 보강 (숙소·저녁 정리는 전체 합친 뒤 수행)
        List<ItineraryDraft.Day> checked = adjusted;
        if (!wants.isEmpty() || scope.multi() || ItineraryTheme.foodie(fullReq.style())) {
            checked = ensureRequested(checked, routed.pool(), subReq, wants, own, localOpenFrom, false);
        }

        // 그날 도시의 이동 한도로 점검 (도시 사이 이동은 세지 않는다)
        for (int i = 0; i < checked.size() && i < k; i++) {
            if (validator.dayKm(checked.get(i), routed.pool()) > scope.dailyLimitKm()) {
                own.add(dayNos.get(i) + "일차 이동이 길어요");
            }
        }

        // 전역 일차 번호·실제 날짜·실제 날씨·좌표 연결
        Map<Integer, ItineraryDraft.Day> byGlobal = new LinkedHashMap<>();
        for (int i = 0; i < k; i++) {
            int globalDay = dayNos.get(i);
            LocalDate date = fullReq.undated() ? null : fullReq.start().plusDays(globalDay - 1L);
            ItineraryDraft.Weather w = date == null ? null : actualWeather.get(date);
            List<ItineraryDraft.Item> src = i < checked.size() ? checked.get(i).items() : List.of();
            List<ItineraryDraft.Item> withCoords = attachCoords(src, byNo);
            byGlobal.put(globalDay, new ItineraryDraft.Day(globalDay, date, w, withCoords));
        }
        return new GroupOutcome(group, byGlobal, routed.pool(), actualWeather, v.issues(), wants, missing, own,
                rawPool.notes(), simple);
    }

    private Planned assemble(NormalizedRequest req, List<RegionScope> dayRegions, String rName, String title,
            List<Move> moves, Map<Integer, Move> moveByDay, List<GroupOutcome> outcomes,
            Map<Integer, ItineraryDraft.Day> keptDays, ItineraryDraft base, List<CandidatePool> extraPools,
            StepListener syncSteps) {
        int dayCount = dayRegions.size();
        Map<Integer, ItineraryDraft.Day> allDays = new TreeMap<>(keptDays);
        for (GroupOutcome o : outcomes) {
            allDays.putAll(o.daysByGlobalNo());
        }

        List<ItineraryDraft.Day> ordered = new ArrayList<>(dayCount);
        for (int d = 1; d <= dayCount; d++) {
            ItineraryDraft.Day day = allDays.get(d);
            LocalDate date = req.undated() ? null : req.start().plusDays(d - 1L);
            ordered.add(day != null ? day : new ItineraryDraft.Day(d, date, null, List.of()));
        }

        List<CandidatePool> pools = new ArrayList<>(outcomes.stream().map(GroupOutcome::pool).toList());
        pools.addAll(extraPools);
        if (base != null && !keptDays.isEmpty()) {
            // 유지한 날의 숙소·식당 정리에 필요한 좌표 후보 보강
            List<Candidate> keptCands = new ArrayList<>();
            keptDays.values().forEach(d -> d.items().forEach(it -> {
                if (it.lat() != null && it.lng() != null) {
                    keptCands.add(new Candidate(it.attractionNo(), it.name(), DraftEditor.typeOf(it), it.lat(), it.lng(),
                            null, null, 0));
                }
            }));
            if (!keptCands.isEmpty()) {
                pools.add(new CandidatePool(keptCands, List.of(), List.of(), Map.of(), List.of(), List.of()));
            }
        }
        CandidatePool mergedPool = mergePools(pools, req.places());

        // 합친 뒤 마지막 날이 아닌 모든 날은 저녁과 숙소가 그날 도시에 있게, 마지막 날은 숙소가 없게 정리
        Map<Integer, Integer> openFromByIdx = new HashMap<>();
        moveByDay.forEach((dayNo, m) -> openFromByIdx.put(dayNo - 1, m.openFrom()));
        boolean multi = dayRegions.stream().map(RegionScope::sidoCode).distinct().count() >= 2;

        List<String> own = new ArrayList<>();
        List<ItineraryDraft.Day> tidied = ordered;
        if (DraftEditor.untidy(ordered)) {
            DraftEditor editor = new DraftEditor(ordered, mergedPool, EditNote.of(null, dayCount), req, List.of())
                    .maxShift(60).openFrom(openFromByIdx);
            if (multi) {
                editor.maxCityKm(MULTI_CITY_MAX_KM);
            }
            editor.tidy(here -> {
                RegionScope scope = closestScope(dayRegions, here, mergedPool);
                NormalizedRequest nearReq = scope == null ? req : cityCollectRequest(req, scope, List.of());
                return collector.restaurantsNear(nearReq, here);
            });
            own.addAll(editor.warnings());
            List<ItineraryDraft.Day> edited = editor.result(null);
            List<ItineraryDraft.Day> reattached = new ArrayList<>(dayCount);
            for (int i = 0; i < dayCount; i++) {
                ItineraryDraft.Day orig = ordered.get(i);
                reattached.add(new ItineraryDraft.Day(orig.dayNo(), orig.date(), orig.weather(), edited.get(i).items()));
            }
            tidied = reattached;
        }

        // 이동일은 tidy 뒤에도 openFrom 이전 항목이 없도록 보장하고 실내 대안 재선택
        Map<Integer, Candidate> mergedByNo = new HashMap<>();
        mergedPool.attractions().forEach(c -> mergedByNo.put(c.attractionNo(), c));
        List<ItineraryDraft.Day> finalDays = IndoorAltPicker.repick(tidied, mergedPool);
        List<ItineraryDraft.Day> withCoords = new ArrayList<>(dayCount);
        for (ItineraryDraft.Day d : finalDays) {
            withCoords.add(new ItineraryDraft.Day(d.dayNo(), d.date(), d.weather(), attachCoords(d.items(), mergedByNo)));
        }

        syncSteps.step("일정을 점검했어요");

        // 경고 병합: places·wants "찾지 못했어요"는 모든 도시에서 못 찾았을 때만 한 번 남긴다
        List<String> mergedNotes = mergeNotes(outcomes, req.places());
        List<WantFinder.Found> allWants = outcomes.stream().flatMap(o -> o.wants().stream()).toList();
        addWantWarnings(req.wants(), allWants, withCoords, own);
        outcomes.forEach(o -> own.addAll(o.own()));

        boolean few = withCoords.stream().anyMatch(d -> {
            Move m = moveByDay.get(d.dayNo());
            int minItems = m != null && m.openFrom() >= LATE_LUNCH ? 2 : MIN_PER_DAY;
            return d.items().size() < minItems;
        });
        if (few) {
            own.add("후보가 적어 일정이 짧아요");
        }

        List<String> allMissing = outcomes.stream().flatMap(o -> o.missing().stream()).distinct().toList();
        // 다른 도시에서 이미 넣은 장소는 missing 에서 뺀다
        Set<Integer> placedNos = new HashSet<>();
        withCoords.forEach(d -> d.items().forEach(it -> placedNos.add(it.attractionNo())));
        List<String> filteredMissing = allMissing.stream()
                .filter(name -> !isPlacedByName(name, withCoords))
                .toList();

        Set<String> warnings = DraftWarnings.build(mergedNotes, own, filteredMissing, req.places(), mergedPool, withCoords);

        List<ItineraryDraft.Issue> issues = new ArrayList<>(new LinkedHashSet<>(
                outcomes.stream().flatMap(o -> o.issues().stream()).toList()));
        if (base != null && base.issues() != null && !keptDays.isEmpty()) {
            Set<ItineraryDraft.Issue> dedup = new LinkedHashSet<>(issues);
            dedup.addAll(base.issues());
            issues = new ArrayList<>(dedup);
        }

        boolean allSimple = !outcomes.isEmpty() && outcomes.stream().allMatch(GroupOutcome::simple);
        String mode = outcomes.isEmpty() && base != null ? base.mode() : (allSimple ? "SIMPLE" : "AI");

        RegionScope first = dayRegions.getFirst();
        ItineraryDraft.Region region = multi
                ? new ItineraryDraft.Region(first.sidoCode(), first.gugunCode(), rName,
                        first.multi() ? first.gugunCodes() : null)
                : first.toDraftRegion();
        List<ItineraryDraft.Region> draftDayRegions = multi
                ? dayRegions.stream().map(RegionScope::toDraftRegion).toList() : null;

        List<String> keepBase = new ArrayList<>(req.places() == null ? List.of() : req.places());
        if (base != null && base.places() != null) {
            keepBase.addAll(base.places());
        }
        List<String> keepNames = ItineraryPipeline.keepNames(keepBase, allWants, withCoords);

        return new Planned(region, title, mode, withCoords, issues, new ArrayList<>(warnings), keepNames,
                draftDayRegions, multi ? moves : null);
    }

    // ---------- 이동일 도착 이후 시각 맞추기 (U4) ----------

    /**
     * 이동하는 날 첫 장소를 openFrom 이후로 밀고 이동 시간만큼 이어 붙인다.
     * 점심은 12시 이후 첫 식사, 저녁은 18시 이후, openFrom >= 13:30 이면 점심 제외.
     * 저녁 시작이 19:30을 넘으면 저녁 전 볼거리를 하나씩 뺀다("세계유산"·요청 장소는 마지막까지 남기고, 볼거리는 최소 1곳 남긴다).
     */
    static List<ItineraryDraft.Item> shiftAfterArrival(List<ItineraryDraft.Item> items, int openFrom,
            Map<Integer, Candidate> byNo, String transport, List<String> requestedPlaces) {
        if (items == null || items.isEmpty()) {
            return List.of();
        }
        List<ItineraryDraft.Item> work = new ArrayList<>(items);
        if (openFrom >= LATE_LUNCH) {
            int lunchIdx = findLunchIndex(work);
            if (lunchIdx >= 0) {
                work.remove(lunchIdx);
            }
        }
        boolean pullToOpen = false;
        List<ItineraryDraft.Item> scheduled = scheduleMovingDay(work, openFrom, pullToOpen, byNo, transport);
        int dinnerStart = dinnerStart(scheduled, openFrom);
        if (dinnerStart > LATEST_DINNER) {
            pullToOpen = true;
            scheduled = scheduleMovingDay(work, openFrom, pullToOpen, byNo, transport);
            dinnerStart = dinnerStart(scheduled, openFrom);
        }
        while (dinnerStart > LATEST_DINNER) {
            int dropIdx = pickDroppableBeforeDinner(work, openFrom, requestedPlaces);
            if (dropIdx < 0) {
                break;
            }
            work.remove(dropIdx);
            scheduled = scheduleMovingDay(work, openFrom, pullToOpen, byNo, transport);
            dinnerStart = dinnerStart(scheduled, openFrom);
        }
        return renumber(scheduled);
    }

    private static List<ItineraryDraft.Item> scheduleMovingDay(List<ItineraryDraft.Item> work, int openFrom,
            boolean pullToOpen, Map<Integer, Candidate> byNo, String transport) {
        int lunchIdx = openFrom >= LATE_LUNCH ? -1 : findLunchIndex(work);
        List<ItineraryDraft.Item> out = new ArrayList<>(work.size());
        for (int i = 0; i < work.size(); i++) {
            ItineraryDraft.Item it = work.get(i);
            boolean meal = isMeal(it);
            boolean isLunch = meal && i == lunchIdx;
            boolean isDinner = meal && !isLunch;
            boolean isLodging = DraftEditor.typeOf(it) == LODGING;
            int origStart = ItineraryRoutePlanner.minutes(it.time(), openFrom);
            int start;
            if (out.isEmpty()) {
                start = pullToOpen ? openFrom : Math.max(openFrom, origStart);
                if (isLunch) {
                    start = Math.max(start, NOON);
                } else if (isDinner) {
                    start = Math.max(start, DINNER);
                } else if (isLodging) {
                    start = Math.max(start, LODGING_FLOOR);
                }
            } else {
                int travel = travelMin(out.getLast(), it, byNo, transport);
                int earliest = endMin(out.getLast()) + travel;
                if (isLunch) {
                    start = Math.max(earliest, NOON);
                } else if (isDinner) {
                    start = Math.max(earliest, DINNER);
                } else if (isLodging) {
                    start = Math.max(earliest, Math.max(LODGING_FLOOR, origStart));
                } else {
                    start = it.fixedTime() && origStart >= earliest ? origStart : earliest;
                }
            }
            int stay = it.stayMin() > 0 ? it.stayMin() : (meal || isLodging ? 60 : 90);
            if (isLodging) {
                if (start > LATEST_LODGING) {
                    continue;
                }
                stay = Math.min(stay, Math.max(30, DAY_END - start));
            } else if (start + stay > DAY_END) {
                if (start <= DAY_END - 30 && (isDinner || out.isEmpty())) {
                    stay = DAY_END - start;
                } else {
                    continue;
                }
            }
            out.add(new ItineraryDraft.Item(out.size() + 1, it.attractionNo(), it.name(), it.contentType(),
                    formatTime(start), stay, it.reason(), it.indoorAlt(), it.lat(), it.lng(), it.fixedTime()));
        }
        return out;
    }

    private static int findLunchIndex(List<ItineraryDraft.Item> items) {
        List<Integer> meals = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            if (isMeal(items.get(i))) {
                meals.add(i);
            }
        }
        if (meals.size() >= 2) {
            return meals.getFirst();
        }
        if (meals.size() == 1) {
            int idx = meals.getFirst();
            int orig = ItineraryRoutePlanner.minutes(items.get(idx).time(), NOON);
            return orig < 15 * 60 + 30 ? idx : -1;
        }
        return -1;
    }

    private static int findDinnerIndex(List<ItineraryDraft.Item> items, int openFrom) {
        int lunchIdx = openFrom >= LATE_LUNCH ? -1 : findLunchIndex(items);
        for (int i = 0; i < items.size(); i++) {
            if (isMeal(items.get(i)) && i != lunchIdx) {
                return i;
            }
        }
        return -1;
    }

    private static int dinnerStart(List<ItineraryDraft.Item> items, int openFrom) {
        int idx = findDinnerIndex(items, openFrom);
        return idx < 0 ? -1 : ItineraryRoutePlanner.minutes(items.get(idx).time(), -1);
    }

    /** 저녁 전 볼거리(보호 대상 제외 → 카페 → 보호 대상) 하나를 고른다. 볼거리는 최소 1곳 남긴다 */
    private static int pickDroppableBeforeDinner(List<ItineraryDraft.Item> work, int openFrom,
            List<String> requestedPlaces) {
        int dinnerIdx = findDinnerIndex(work, openFrom);
        if (dinnerIdx <= 0) {
            return -1;
        }
        long totalSights = work.stream().filter(MultiCityPlanner::isSight).count();
        if (totalSights > 1) {
            for (int i = dinnerIdx - 1; i >= 0; i--) {
                ItineraryDraft.Item it = work.get(i);
                if (isSight(it) && !isProtected(it, requestedPlaces)) {
                    return i;
                }
            }
        }
        for (int i = dinnerIdx - 1; i >= 0; i--) {
            ItineraryDraft.Item it = work.get(i);
            if (DraftEditor.typeOf(it) == RESTAURANT && !isMeal(it) && !isProtected(it, requestedPlaces)) {
                return i;
            }
        }
        if (totalSights > 1) {
            for (int i = dinnerIdx - 1; i >= 0; i--) {
                ItineraryDraft.Item it = work.get(i);
                if (isSight(it) && !it.fixedTime()) {
                    return i;
                }
            }
        }
        return -1;
    }

    private static boolean isSight(ItineraryDraft.Item it) {
        int t = DraftEditor.typeOf(it);
        return t != RESTAURANT && t != LODGING;
    }

    private static boolean isMeal(ItineraryDraft.Item it) {
        return DraftEditor.typeOf(it) == RESTAURANT && !ItineraryRoutePlanner.isDessertOrCafe(it.name());
    }

    private static boolean isProtected(ItineraryDraft.Item it, List<String> requestedPlaces) {
        return it.fixedTime()
                || (it.name() != null && it.name().contains("세계유산"))
                || ItineraryTheme.requested(requestedPlaces, it.name());
    }

    private static boolean firstBefore(List<ItineraryDraft.Item> items, int openFrom) {
        if (items == null || items.isEmpty()) {
            return false;
        }
        int first = ItineraryRoutePlanner.minutes(items.getFirst().time(), -1);
        return first >= 0 && first < openFrom;
    }

    private static int travelMin(ItineraryDraft.Item from, ItineraryDraft.Item to, Map<Integer, Candidate> byNo,
            String transport) {
        Candidate a = candidateOf(from, byNo);
        Candidate b = candidateOf(to, byNo);
        return a == null || b == null ? 15 : ItineraryRoutePlanner.travelMinutes(a, b, transport);
    }

    private static Candidate candidateOf(ItineraryDraft.Item it, Map<Integer, Candidate> byNo) {
        Candidate c = byNo.get(it.attractionNo());
        if (c != null) {
            return c;
        }
        return it.lat() != null && it.lng() != null
                ? new Candidate(it.attractionNo(), it.name(), DraftEditor.typeOf(it), it.lat(), it.lng(), null, null, 0)
                : null;
    }

    private static int endMin(ItineraryDraft.Item it) {
        return ItineraryRoutePlanner.minutes(it.time(), 10 * 60) + it.stayMin();
    }

    private static List<ItineraryDraft.Item> renumber(List<ItineraryDraft.Item> items) {
        List<ItineraryDraft.Item> out = new ArrayList<>(items.size());
        for (int i = 0; i < items.size(); i++) {
            ItineraryDraft.Item it = items.get(i);
            out.add(it.seq() == i + 1 ? it : it.scheduled(i + 1, it.time()));
        }
        return out;
    }

    // ---------- 도우미 ----------

    /** 이어진 같은 도시는 한 번만 적어 "서울 → 부산 → 서울" 형태를 만든다 */
    static String routeName(List<RegionScope> dayRegions) {
        List<String> parts = new ArrayList<>();
        RegionScope prev = null;
        for (RegionScope s : dayRegions) {
            if (prev == null || !prev.sameArea(s)) {
                parts.add(s.name());
                prev = s;
            }
        }
        return String.join(" → ", parts);
    }

    static String titleOf(String regionName, int dayCount) {
        return regionName + (dayCount == 1 ? " 당일치기" : " " + (dayCount - 1) + "박 " + dayCount + "일");
    }

    /** 두 도시 사이에 시외 이동편이 필요한지 (다른 시도, 또는 같은 도 안의 서로 다른 시군) */
    static boolean needsMove(RegionScope from, RegionScope to) {
        if (from == null || to == null || from.sameArea(to)) {
            return false;
        }
        if (from.sidoCode() != to.sidoCode()) {
            return true;
        }
        return from.sidoCode() > 8 && from.gugunCode() != null && to.gugunCode() != null;
    }

    /** wants 말에 특정 도시 이름이 들어 있으면 그 도시에만 넘기고, 없으면 모든 도시에 넘긴다 */
    static List<String> wantsForCity(List<String> allWants, RegionScope target, List<RegionScope> allCities) {
        if (allWants == null || allWants.isEmpty()) {
            return List.of();
        }
        List<RegionScope> distinct = distinctScopes(allCities);
        List<String> out = new ArrayList<>();
        for (String w : allWants) {
            List<RegionScope> matched = distinct.stream().filter(s -> mentionsScope(w, s)).toList();
            if (matched.isEmpty() || matched.stream().anyMatch(s -> s.sameArea(target))) {
                out.add(w);
            }
        }
        return out;
    }

    private static boolean mentionsScope(String text, RegionScope scope) {
        if (text == null || text.isBlank() || scope == null || scope.name() == null) {
            return false;
        }
        for (String raw : scope.name().split("[\\s,/·]+")) {
            if (Spoken.mentionsToken(text, raw)) {
                return true;
            }
        }
        return false;
    }

    private List<Move> findMoves(List<RegionScope> dayRegions, NormalizedRequest req, String said) {
        List<CityTransit.Query> queries = new ArrayList<>();
        for (int dayNo = 2; dayNo <= dayRegions.size(); dayNo++) {
            RegionScope from = dayRegions.get(dayNo - 2);
            RegionScope to = dayRegions.get(dayNo - 1);
            if (needsMove(from, to)) {
                LocalDate moveDate = req.undated() ? null : req.start().plusDays(dayNo - 1L);
                queries.add(new CityTransit.Query(dayNo, from, to, moveDate, req.transport(), said));
            }
        }
        return queries.isEmpty() ? List.of() : cityTransit.findAll(queries);
    }

    private static Move findReusableMove(ItineraryDraft base, List<RegionScope> baseScopes, RegionScope from,
            RegionScope to, LocalDate moveDate, int newDayNo) {
        for (Move m : base.moves()) {
            int oldIdx = m.dayNo() - 1;
            if (oldIdx < 1 || oldIdx >= baseScopes.size()) {
                continue;
            }
            if (!baseScopes.get(oldIdx - 1).sameArea(from) || !baseScopes.get(oldIdx).sameArea(to)) {
                continue;
            }
            if (moveDate != null) {
                LocalDate oldDate = base.startDate() == null ? null : base.startDate().plusDays(oldIdx);
                if (!moveDate.equals(oldDate)) {
                    continue;
                }
            }
            return m.dayNo() == newDayNo ? m
                    : new Move(newDayNo, m.from(), m.to(), m.mode(), m.carrier(), m.vehicleNo(), m.depId(), m.depName(),
                            m.arrId(), m.arrName(), m.depTime(), m.arrTime(), m.minutes(), m.fare(), m.estimated(),
                            m.reference());
        }
        return null;
    }

    private static boolean busOrRailChanged(ItineraryDraft base, String said) {
        if (said == null || said.isBlank()) {
            return false;
        }
        boolean wantsBus = CityTransit.wantsBus(said);
        boolean wantsRail = RAIL_SAID.matcher(said).find();
        if (!wantsBus && !wantsRail) {
            return false;
        }
        for (Move m : base.moves()) {
            boolean isBus = "EXPRESS".equals(m.mode()) || "INTERCITY".equals(m.mode());
            boolean isRail = "TRAIN".equals(m.mode());
            if (wantsBus && !isBus && !"AIR".equals(m.mode())) {
                return true;
            }
            if (wantsRail && !isRail && !"AIR".equals(m.mode())) {
                return true;
            }
        }
        return false;
    }

    private static List<CityGroup> groupByCity(List<RegionScope> dayRegions) {
        List<Integer> allDays = new ArrayList<>(dayRegions.size());
        for (int i = 1; i <= dayRegions.size(); i++) {
            allDays.add(i);
        }
        return groupSelectedDays(dayRegions, allDays);
    }

    private static List<CityGroup> groupSelectedDays(List<RegionScope> dayRegions, List<Integer> selectedDayNos) {
        Map<CityKey, CityGroup> map = new LinkedHashMap<>();
        for (int dayNo : selectedDayNos) {
            RegionScope s = dayRegions.get(dayNo - 1);
            CityKey key = CityKey.of(s);
            map.computeIfAbsent(key, k -> new CityGroup(s, new ArrayList<>())).dayNos().add(dayNo);
        }
        return List.copyOf(map.values());
    }

    private static List<RegionScope> distinctScopes(List<RegionScope> dayRegions) {
        Map<CityKey, RegionScope> map = new LinkedHashMap<>();
        for (RegionScope s : dayRegions) {
            map.putIfAbsent(CityKey.of(s), s);
        }
        return List.copyOf(map.values());
    }

    private static NormalizedRequest cityCollectRequest(NormalizedRequest fullReq, RegionScope scope,
            List<String> cityWants) {
        return new NormalizedRequest(scope, fullReq.start(), fullReq.end(), fullReq.people(), fullReq.companions(),
                fullReq.style(), List.of(), null, fullReq.refineNote(), fullReq.places(), fullReq.undated(),
                fullReq.transport(), cityWants, fullReq.avoid(), List.of());
    }

    private static Map<LocalDate, ItineraryDraft.Weather> filterWeather(Map<LocalDate, ItineraryDraft.Weather> raw,
            NormalizedRequest fullReq, List<Integer> dayNos) {
        if (fullReq.undated() || raw == null || raw.isEmpty()) {
            return Map.of();
        }
        Map<LocalDate, ItineraryDraft.Weather> out = new TreeMap<>();
        for (int dayNo : dayNos) {
            LocalDate d = fullReq.start().plusDays(dayNo - 1L);
            ItineraryDraft.Weather w = raw.get(d);
            if (w != null) {
                out.put(d, w);
            }
        }
        return out;
    }

    private static Map<LocalDate, ItineraryDraft.Weather> remapWeather(Map<LocalDate, ItineraryDraft.Weather> actual,
            NormalizedRequest fullReq, List<Integer> dayNos, LocalDate subStart) {
        if (fullReq.undated() || actual == null || actual.isEmpty()) {
            return Map.of();
        }
        Map<LocalDate, ItineraryDraft.Weather> out = new TreeMap<>();
        for (int i = 0; i < dayNos.size(); i++) {
            LocalDate actualDate = fullReq.start().plusDays(dayNos.get(i) - 1L);
            ItineraryDraft.Weather w = actual.get(actualDate);
            if (w != null) {
                out.put(subStart.plusDays(i), w);
            }
        }
        return out;
    }

    private static String arrivalNote(String baseNote, List<Integer> dayNos, Map<Integer, Move> moveByDay) {
        List<String> parts = new ArrayList<>();
        if (baseNote != null && !baseNote.isBlank()) {
            parts.add(baseNote.trim());
        }
        for (int i = 0; i < dayNos.size(); i++) {
            Move m = moveByDay.get(dayNos.get(i));
            if (m != null) {
                parts.add((i + 1) + "일차는 " + formatTime(m.openFrom()) + " 쯤 도착하니 그 뒤부터 짠다");
            }
        }
        return parts.isEmpty() ? null : String.join(". ", parts);
    }

    private static List<String> remapDayWarnings(List<String> warnings, List<Integer> dayNos) {
        if (warnings == null || warnings.isEmpty()) {
            return List.of();
        }
        List<String> out = new ArrayList<>(warnings.size());
        Pattern p = Pattern.compile("^(\\d+)일차");
        for (String w : warnings) {
            Matcher m = p.matcher(w);
            if (m.find()) {
                int local = Integer.parseInt(m.group(1));
                if (local >= 1 && local <= dayNos.size()) {
                    out.add(dayNos.get(local - 1) + "일차" + w.substring(m.end()));
                    continue;
                }
            }
            out.add(w);
        }
        return out;
    }

    private static CandidatePool mergePools(List<CandidatePool> pools, List<String> requestedPlaces) {
        Map<Integer, Candidate> attrs = new LinkedHashMap<>();
        List<com.ssafy.bu0305.model.dto.Hotplace> hotplaces = new ArrayList<>();
        List<com.ssafy.bu0305.model.dto.Board> reviews = new ArrayList<>();
        Map<LocalDate, ItineraryDraft.Weather> weather = new TreeMap<>();
        List<com.ssafy.bu0305.model.dto.News> news = new ArrayList<>();
        Set<String> notes = new LinkedHashSet<>();
        Map<String, List<Integer>> wants = new LinkedHashMap<>();
        Set<String> notFoundAll = null;

        for (CandidatePool p : pools) {
            if (p == null) {
                continue;
            }
            if (p.attractions() != null) {
                p.attractions().forEach(c -> attrs.putIfAbsent(c.attractionNo(), c));
            }
            if (p.hotplaces() != null) {
                hotplaces.addAll(p.hotplaces());
            }
            if (p.reviews() != null) {
                reviews.addAll(p.reviews());
            }
            if (p.weather() != null) {
                weather.putAll(p.weather());
            }
            if (p.news() != null) {
                news.addAll(p.news());
            }
            if (p.wants() != null) {
                p.wants().forEach((k, v) -> wants.merge(k, new ArrayList<>(v), (a, b) -> {
                    Set<Integer> s = new LinkedHashSet<>(a);
                    s.addAll(b);
                    return new ArrayList<>(s);
                }));
            }
            Set<String> missedHere = new HashSet<>();
            if (p.notes() != null) {
                for (String n : p.notes()) {
                    Matcher m = NOT_FOUND.matcher(n);
                    if (m.matches()) {
                        missedHere.add(m.group(1));
                    } else {
                        notes.add(n);
                    }
                }
            }
            if (notFoundAll == null) {
                notFoundAll = new LinkedHashSet<>(missedHere);
            } else {
                notFoundAll.retainAll(missedHere);
            }
        }
        if (notFoundAll != null && requestedPlaces != null) {
            for (String p : requestedPlaces) {
                if (notFoundAll.contains(p)) {
                    notes.add("'" + p + "'은(는) 여행지 자료에서 찾지 못했어요");
                }
            }
        }
        return new CandidatePool(List.copyOf(attrs.values()), hotplaces, reviews, weather, news, List.copyOf(notes),
                wants);
    }

    /** 모든 도시에서 못 찾은 places 만 "찾지 못했어요" 한 번 남긴다 */
    private static List<String> mergeNotes(List<GroupOutcome> outcomes, List<String> requestedPlaces) {
        Set<String> notes = new LinkedHashSet<>();
        Set<String> missedInAll = null;
        for (GroupOutcome o : outcomes) {
            Set<String> missedHere = new HashSet<>();
            for (String n : o.notes()) {
                Matcher m = NOT_FOUND.matcher(n);
                if (m.matches()) {
                    missedHere.add(m.group(1));
                } else {
                    notes.add(n);
                }
            }
            if (missedInAll == null) {
                missedInAll = new LinkedHashSet<>(missedHere);
            } else {
                missedInAll.retainAll(missedHere);
            }
        }
        if (missedInAll != null && requestedPlaces != null) {
            for (String p : requestedPlaces) {
                if (missedInAll.contains(p)) {
                    notes.add("'" + p + "'은(는) 여행지 자료에서 찾지 못했어요");
                }
            }
        }
        return List.copyOf(notes);
    }

    /** wants 도 모든 도시에서 못 찾았을 때만 한 번 남긴다 */
    private static void addWantWarnings(List<String> requestedWants, List<WantFinder.Found> foundAll,
            List<ItineraryDraft.Day> days, List<String> own) {
        if (requestedWants == null || requestedWants.isEmpty()) {
            return;
        }
        Set<Integer> placed = new HashSet<>();
        days.forEach(d -> d.items().forEach(it -> placed.add(it.attractionNo())));
        for (String w : requestedWants) {
            List<WantFinder.Found> list = foundAll.stream().filter(f -> w.equals(f.want())).toList();
            if (list.isEmpty()) {
                continue;
            }
            boolean anyHit = list.stream().anyMatch(f -> !f.hits().isEmpty());
            if (!anyHit) {
                own.add("'" + w + "'은(는) 여행지 자료에서 찾지 못했어요");
                continue;
            }
            boolean anyPlaced = list.stream().anyMatch(f -> f.hits().stream().anyMatch(c -> placed.contains(c.attractionNo())));
            if (!anyPlaced && list.stream().noneMatch(WantFinder.Found::anyMeal)) {
                own.add(DraftWarnings.notPlaced(w));
            }
        }
    }

    private static boolean isPlacedByName(String name, List<ItineraryDraft.Day> days) {
        return days.stream().flatMap(d -> d.items().stream())
                .anyMatch(it -> ItineraryTheme.requested(List.of(name), it.name()));
    }

    private static List<ItineraryDraft.Item> attachCoords(List<ItineraryDraft.Item> items,
            Map<Integer, Candidate> byNo) {
        List<ItineraryDraft.Item> out = new ArrayList<>(items.size());
        for (ItineraryDraft.Item it : items) {
            Candidate c = byNo.get(it.attractionNo());
            Double lat = it.lat() != null ? it.lat() : (c != null ? c.lat() : null);
            Double lng = it.lng() != null ? it.lng() : (c != null ? c.lng() : null);
            out.add(new ItineraryDraft.Item(it.seq(), it.attractionNo(), it.name(), it.contentType(), it.time(),
                    it.stayMin(), it.reason(), it.indoorAlt(), lat, lng, it.fixedTime()));
        }
        return out;
    }

    private List<ItineraryDraft.Day> ensureRequested(List<ItineraryDraft.Day> days, CandidatePool pool,
            NormalizedRequest req, List<WantFinder.Found> wants, List<String> own, Map<Integer, Integer> openFrom,
            boolean doTidy) {
        DraftEditor editor = new DraftEditor(days, pool, EditNote.of(null, days.size()), req, List.of())
                .maxShift(60).openFrom(openFrom);
        List<String> wantWarns = new ArrayList<>();
        ItineraryPipeline.ensureWants(editor, wants.stream().filter(w -> !w.anyMeal() && !editor.contains(w)).toList(),
                doTidy ? own : wantWarns);
        ItineraryPipeline.ensureGuguns(editor, pool, req.region(), own, true);
        if (doTidy) {
            editor.tidy(here -> collector.restaurantsNear(req, here));
        }
        if (ItineraryTheme.foodie(req.style())) {
            editor.ensureFood(here -> collector.restaurantsNear(req, here), true);
        }
        own.addAll(editor.warnings());
        List<ItineraryDraft.Day> out = editor.result(null);
        List<ItineraryDraft.Day> dated = new ArrayList<>(out.size());
        for (int i = 0; i < out.size(); i++) {
            ItineraryDraft.Day d = days.get(i);
            dated.add(new ItineraryDraft.Day(d.dayNo(), d.date(), d.weather(), out.get(i).items()));
        }
        return dated;
    }

    private List<WantFinder.Found> findWants(NormalizedRequest req) {
        List<WantFinder.Found> found = req.wants().isEmpty() ? List.of() : collector.findWants(req);
        return found == null ? List.of() : found;
    }

    private static Map<String, List<Candidate>> pickWants(List<WantFinder.Found> wants, NormalizedRequest req) {
        Map<String, List<Candidate>> out = new LinkedHashMap<>();
        for (WantFinder.Found w : wants) {
            if (!w.anyMeal()) {
                out.put(w.want(), CandidatePicker.pick(w.hits(), 8, Objects.hash(w.want(), req.start())));
            }
        }
        return out;
    }

    private List<JudgedIssue> judgeOrEmpty(NormalizedRequest req, CandidatePool pool) {
        try {
            return judge.judge(req, pool);
        } catch (AiStepException e) {
            return List.of();
        }
    }

    private String retryReason(Validation v, CandidatePool pool, RegionScope region) {
        List<String> reasons = new ArrayList<>();
        if (v.overLimitDay() != null) {
            long km = v.days().stream().filter(d -> d.dayNo() == v.overLimitDay()).findFirst()
                    .map(d -> Math.round(validator.dayKm(d, pool))).orElse(0L);
            reasons.add(v.overLimitDay() + "일차 이동이 " + km + "km로 길어요");
        }
        if (region.multi()) {
            Set<Integer> visited = new HashSet<>(v.days().stream().flatMap(d -> d.items().stream())
                    .map(ItineraryDraft.Item::attractionNo).toList());
            for (int code : region.gugunCodes()) {
                if (pool.attractions().stream().noneMatch(c -> visited.contains(c.attractionNo())
                        && Integer.valueOf(code).equals(c.gugunCode()))) {
                    reasons.add(region.gugunName(code) + " 장소가 하나도 없어요");
                }
            }
        }
        return reasons.isEmpty() ? null : String.join(", ", reasons);
    }

    private static StepListener sync(StepListener steps) {
        if (steps == null) {
            return text -> {
            };
        }
        return text -> {
            synchronized (steps) {
                steps.step(text);
            }
        };
    }

    static String formatTime(int minutes) {
        int clamped = Math.min(Math.max(minutes, 0), DAY_END - 1);
        return LocalTime.ofSecondOfDay(clamped * 60L).format(HHMM);
    }
}
