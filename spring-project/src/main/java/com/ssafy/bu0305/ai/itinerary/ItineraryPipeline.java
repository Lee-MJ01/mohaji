package com.ssafy.bu0305.ai.itinerary;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.chat.DraftStore;
import com.ssafy.bu0305.model.service.PopularRegionService;
import com.ssafy.bu0305.ai.itinerary.DraftValidator.Validation;
import com.ssafy.bu0305.ai.itinerary.IssueJudge.JudgedIssue;
import com.ssafy.bu0305.ai.itinerary.ItineraryRoutePlanner.Routed;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** 요청 정리 → 자료 수집 → 이슈 판단 → 일정 작성 → 검증 → 저장 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ItineraryPipeline {

    public sealed interface PipelineResult
            permits PipelineResult.Done, PipelineResult.Rejected {

        /** changes 는 기존 초안을 고쳤을 때 실제로 달라진 내용 (새 일정이면 null) */
        record Done(ItineraryDraft draft, String changes) implements PipelineResult {
            public Done(ItineraryDraft draft) {
                this(draft, null);
            }
        }

        record Rejected(String message) implements PipelineResult {
        }
    }

    static final String EDIT_FAILED = "일정을 고치지 못했어요. 기존 일정은 그대로 남아 있어요. 고쳤다고 말하지 말고, 잠시 후 다시 부탁해 달라고 안내하세요.";
    private static final int MIN_PER_DAY = 3;
    private static final int KEEP_NAMES = 20;

    private final RequestNormalizer normalizer;
    private final CandidateCollector collector;
    private final IssueJudge judge;
    private final ItineraryComposer composer;
    private final SimpleComposer simpleComposer;
    private final ItineraryRoutePlanner routePlanner;
    private final DraftValidator validator;
    private final Clock clock;
    private final PopularRegionService popularRegionService;

    public PipelineResult run(ItineraryRequest request, String conversationId, DraftStore store,
            StepListener steps) {
        return run(request, conversationId, store, steps, null);
    }

    /** message 는 사용자가 이번에 보낸 말. 기존 초안을 고칠 때 AI 가 넘긴 값이 정말 말한 것인지 확인하는 데 쓴다 */
    public PipelineResult run(ItineraryRequest given, String conversationId, DraftStore store,
            StepListener steps, String message) {
        ItineraryRequest asked = Spoken.period(given, message);
        ItineraryDraft base = findBase(asked, conversationId, store, message);
        ItineraryRequest request = base == null ? asked : spoken(asked, base, message);
        BaseDraft.Merged merged = base == null ? new BaseDraft.Merged(request, BaseDraft.Region.SAME)
                : BaseDraft.merge(request, base, normalizer);
        NormalizeResult normalized = normalizer.normalize(merged.request());
        if (normalized instanceof NormalizeResult.Rejected rejected) {
            return new PipelineResult.Rejected(rejected.message());
        }
        NormalizedRequest req = ((NormalizeResult.Ok) normalized).request();
        String again = null;
        List<Integer> removed = base == null || base.removed() == null ? List.of() : base.removed();
        if (base != null) {
            req = withAssumptions(req, BaseDraft.assumptions(base, request, req, merged.region()));
            boolean rebuild = Boolean.TRUE.equals(request.rebuild());
            if (!rebuild && merged.region() == BaseDraft.Region.CHANGED && base.region().sidoCode() != req.region().sidoCode()
                    && BaseDraft.onlySomeDays(request.refineNote(), base)) {
                return new PipelineResult.Rejected("한 일정에는 한 시도 안의 지역만 넣을 수 있어 고치지 않았어요. 기존 일정은 그대로예요. "
                        + req.region().name() + " 일정을 따로 만들지 사용자에게 물어보세요.");
            }
            if (!baseNosOf(base).isEmpty() && !rebuild && merged.region() != BaseDraft.Region.CHANGED) {
                return edit(req, base, merged.region(), conversationId, store, steps, message);
            }
            if (!baseNosOf(base).isEmpty()) {
                // 처음부터 다시 짜거나 지역이 바뀌면 조건만 이어받고 장소는 새로 고른다
                again = rebuild ? "처음부터 다시 짜 달라고 했어요. 되도록 이전과 다른 곳으로 골라요. 이전 장소: " + names(base) : null;
                base = null;
            }
        }
        int dayCount = (int) ChronoUnit.DAYS.between(req.start(), req.end()) + 1;
        String title = req.region().name() + (dayCount == 1 ? " 당일치기" : " " + (dayCount - 1) + "박 " + dayCount + "일");
        steps.step(title + "로 정리했어요");

        List<Integer> baseNos = baseNosOf(base);

        CandidatePool pool = collector.collect(req, baseNos, steps).without(removed, req.places());

        List<JudgedIssue> judged;
        try {
            judged = judge.judge(req, pool);
        } catch (AiStepException e) {
            judged = List.of();
        }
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
        Routed routed = routePlanner.plan(days, req, pool, judged, removedNosOf(base, days));
        Validation v = validator.validate(routed.days(), judged, routed.pool(), req.region());

        String reason = simple ? null : retryReason(v, routed.pool(), req.region());
        if (reason != null) {
            try {
                ItineraryComposer.Composed retried = composer.compose(req, pool, judged, base, reason);
                routed = routePlanner.plan(retried.days(), req, pool, judged, removedNosOf(base, retried.days()));
                v = validator.validate(routed.days(), judged, routed.pool(), req.region());
                missing = retried.missing(); // 다시 짠 결과가 기준이다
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
        if (!wants.isEmpty() || req.region().multi() || ItineraryTheme.foodie(req.style()) || DraftEditor.untidy(checked)) {
            checked = ensureRequested(checked, routed.pool(), req, wants, own);
        }
        List<ItineraryDraft.Day> finalDays = IndoorAltPicker.repick(checked, routed.pool());
        Set<String> warnings = DraftWarnings.build(pool.notes(), own, missing, req.places(), routed.pool(), finalDays);

        java.util.Map<Integer, CandidatePool.Candidate> byNo = new java.util.HashMap<>();
        if (routed.pool() != null && routed.pool().attractions() != null) {
            for (CandidatePool.Candidate c : routed.pool().attractions()) {
                byNo.put(c.attractionNo(), c);
            }
        }
        List<ItineraryDraft.Day> filled = new ArrayList<>();
        for (ItineraryDraft.Day d : finalDays) {
            LocalDate date = req.undated() ? null : d.date();
            ItineraryDraft.Weather w = date == null || pool.weather() == null ? null : pool.weather().get(date);
            List<ItineraryDraft.Item> withCoords = new ArrayList<>(d.items().size());
            for (ItineraryDraft.Item it : d.items()) {
                CandidatePool.Candidate c = byNo.get(it.attractionNo());
                Double lat = it.lat() != null ? it.lat() : (c != null ? c.lat() : null);
                Double lng = it.lng() != null ? it.lng() : (c != null ? c.lng() : null);
                withCoords.add(new ItineraryDraft.Item(it.seq(), it.attractionNo(), it.name(), it.contentType(),
                        it.time(), it.stayMin(), it.reason(), it.indoorAlt(), lat, lng, it.fixedTime()));
            }
            filled.add(new ItineraryDraft.Day(d.dayNo(), date, w, withCoords));
        }
        // 날짜 미정 초안은 저장할 때 일차 수로 기간을 정하므로, 후보가 부족해도 일차는 남긴다.
        while (req.undated() && filled.size() < dayCount) {
            filled.add(new ItineraryDraft.Day(filled.size() + 1, null, null, List.of()));
        }

        ItineraryDraft draft = draft(req, regionOf(req.region()), title, simple ? "SIMPLE" : "AI", filled, v.issues(),
                new ArrayList<>(warnings), conversationId, keepNames(req.places(), wants, filled), removed);
        save(draft, store);
        return new PipelineResult.Done(draft);
    }

    /**
     * 고칠 기준 초안. 번호로 찾되 같은 대화의 것만 쓴다. 번호가 없거나 틀렸어도 고쳐 달라는 요청이면 이 대화의 가장 최근 초안을 쓰고,
     * 그 초안과 지역이 다르면 새 일정으로 본다.
     */
    /** 말하지 않은 값은 비운다. 다만 "경포대도 넣어줘"처럼 옆 도시의 장소를 이름으로 더하면 지역을 말하지 않았어도 넓힌다 */
    private ItineraryRequest spoken(ItineraryRequest asked, ItineraryDraft base, String message) {
        ItineraryRequest said = Spoken.only(asked, base, message);
        if (said.region() != null || BaseDraft.blank(asked.region()) || empty(asked.places())) {
            return said;
        }
        RegionScope scope = normalizer.scope(asked.region());
        return scope != null && BaseDraft.compare(scope, base, message) == BaseDraft.Region.EXPANDED
                ? said.withRegion(asked.region()) : said;
    }

    private ItineraryDraft findBase(ItineraryRequest r, String conversationId, DraftStore store, String message) {
        ItineraryDraft base = r.baseDraftId() == null ? null : store.find(r.baseDraftId()).orElse(null);
        if (base != null && Objects.equals(base.conversationId(), conversationId)) {
            return base;
        }
        if (base != null) {
            log.info("다른 대화의 초안은 기준으로 쓰지 않아요");
        }
        boolean trip = !BaseDraft.blank(r.startDate()) || !BaseDraft.blank(r.endDate()) || r.nights() != null; // 새 일정이면 보통 기간을 함께 말한다
        boolean parts = !(empty(r.wants()) && empty(r.avoid()) && empty(r.places()));
        if (BaseDraft.blank(r.baseDraftId()) && BaseDraft.blank(r.refineNote()) && !BaseDraft.blank(r.region())
                && !(parts && !trip)) {
            return null;
        }
        base = store.latest(conversationId).orElse(null);
        if (base == null || base.region() == null || BaseDraft.blank(r.region())) {
            return base;
        }
        RegionScope asked = normalizer.scope(r.region());
        return asked == null || !BaseDraft.blank(message) && !Spoken.region(r.region(), base, message) || BaseDraft.compare(asked, base, r.refineNote()) != BaseDraft.Region.CHANGED ? base
                : null;
    }

    /** 기존 초안에 편집만 적용한다. 말하지 않은 장소·날·시각은 그대로 두고, 고치지 못하면 저장하지 않는다 */
    private PipelineResult edit(NormalizedRequest req, ItineraryDraft base, BaseDraft.Region change, String conversationId,
            DraftStore store, StepListener steps, String message) {
        int dayCount = (int) ChronoUnit.DAYS.between(req.start(), req.end()) + 1;
        int baseDays = base.days().size();
        ItineraryDraft.Region region = change == BaseDraft.Region.SAME && base.region() != null ? base.region()
                : regionOf(req.region());
        String title = region.name() + (dayCount == 1 ? " 당일치기" : " " + (dayCount - 1) + "박 " + dayCount + "일");
        steps.step(title + " 일정을 고칠게요");

        CandidatePool pool = collector.collect(req, baseNosOf(base), steps);
        EditNote note = EditNote.of(req.refineNote(), baseDays, Spoken.words(message, req.refineNote()));
        Set<Integer> removed = new LinkedHashSet<>(base.removed() == null ? List.of() : base.removed());
        pool = pool.without(removed, req.places());
        List<String> places = req.places() == null ? List.of() : req.places();
        List<String> keep = new ArrayList<>(base.places() == null ? List.of() : base.places());
        keep.addAll(places);
        DraftEditor editor = new DraftEditor(base.days(), pool, note, req, keep);
        if (req.wants().isEmpty() && places.isEmpty() && !Objects.equals(req.avoid(), base.avoid() == null ? List.of() : base.avoid())) {
            editor.onlyAvoided();
        }
        List<String> own = new ArrayList<>();
        List<WantFinder.Found> wants;
        List<JudgedIssue> judged = List.of();
        ItineraryComposer.Edits edits = new ItineraryComposer.Edits(List.of(), List.of(), List.of());
        boolean sameTrip = change == BaseDraft.Region.SAME && base.undated() == req.undated()
                && (req.undated() || req.start().equals(base.startDate()) && req.end().equals(base.endDate()));
        boolean needsAi = !BaseDraft.blank(req.refineNote()) || !req.wants().isEmpty() || dayCount > baseDays
                || places.stream().anyMatch(p -> !editor.containsName(p));
        try {
            wants = findWants(req).stream().map(w -> w.without(removed))
                    .map(w -> WantFinder.isPlainMeal(w) && note.mealTime() != null ? w.at(note.mealTime()) : w).toList();
            pool = pool.withWants(editor.shortlist(wants));
            if (!sameTrip) {
                judged = judgeOrEmpty(req, pool);
                steps.step("통제·행사 소식을 확인했어요");
            }
            editor.addDays(dayCount - baseDays);
            if (needsAi) {
                steps.step("부탁한 부분만 고치고 있어요");
                edits = composer.edit(req, pool, judged, base);
            }
        } catch (AiStepException e) {
            return new PipelineResult.Rejected(EDIT_FAILED);
        }
        if (edits == null) {
            return new PipelineResult.Rejected(EDIT_FAILED);
        }

        editor.mustSee(edits.mustSee());
        editor.apply(edits.edits(), wants, !wants.isEmpty() || !places.isEmpty());
        for (String name : places) {
            List<CandidatePool.Candidate> hit = pool.attractions().stream()
                    .filter(c -> ItineraryTheme.requested(List.of(name), c.name())).limit(1).toList();
            if (!editor.containsName(name) && !hit.isEmpty() && !editor.addNearest(hit, null, "요청한 장소예요")) {
                own.add(DraftWarnings.notPlaced(name));
            }
        }
        ensureWants(editor, wants, own);
        editor.relax(note.relaxDays(edits.relaxDays()));
        if (!req.avoid().isEmpty()) {
            editor.replaceAvoided(here -> collector.restaurantsNear(req, here));
        }
        if (change == BaseDraft.Region.EXPANDED && !ensureGuguns(editor, pool, req.region(), own, false)) {
            return new PipelineResult.Rejected("새 지역에 들를 시간이 모자라 고치지 않았어요. 기존 일정은 그대로예요. ("
                    + String.join(", ", own) + ") 하루를 늘릴지, 어느 날의 어떤 곳을 뺄지 사용자에게 물어보세요.");
        }
        if (ItineraryTheme.foodie(req.style()) && !ItineraryTheme.foodie(base.style())) {
            editor.ensureFood(here -> collector.restaurantsNear(req, here), false);
        }
        if (dayCount != baseDays) {
            editor.dropDays(dayCount);
            CandidatePool all = pool;
            editor.fillNewDays(used -> oneDay(req, all, used));
            editor.fixLodging();
        }
        steps.step("일정을 점검했어요");

        own.addAll(editor.warnings());
        List<ItineraryDraft.Day> days = editor.result(req.undated() ? null : req.start());
        if (days.stream().anyMatch(d -> d.items().isEmpty())) {
            own.add("후보가 적어 일정이 짧아요");
        }
        editor.longDays(req.region().dailyLimitKm()).forEach(n -> own.add(n + "일차 이동이 길어요"));
        Set<String> warnings = DraftWarnings.build(pool.notes(), own, edits.missing(), places, pool, days);
        String changes = changes(req, base, region, dayCount, editor.changes());
        if (changes.isEmpty()) {
            // 자료 수집 문구 중에서는 찾지 못한 요청 장소("'X'은(는) …")만 이유가 된다
            List<String> notes = pool.notes();
            List<String> why = warnings.stream().filter(w -> w.startsWith("'") || !notes.contains(w)).toList();
            return new PipelineResult.Rejected("일정에서 바뀐 것이 없어요. 기존 일정은 그대로예요. "
                    + (why.isEmpty() ? "어느 날의 어떤 장소를 어떻게 바꿀지 사용자에게 물어보세요."
                            : "이유: " + String.join(", ", why)
                                    + " — 고쳤다고 말하지 말고 이 이유를 알린 뒤, 바꿀 수 있는 방법이 있으면 그렇게 할지 물어보세요."));
        }
        days = withWeatherAndAlts(days, base, pool, editor);
        List<ItineraryDraft.Issue> issues = sameTrip ? base.issues()
                : validator.validate(List.of(), judged, pool, req.region()).issues();
        List<String> keepAll = keepNames(keep, wants, days);
        removed.addAll(editor.dismissed());
        days.forEach(d -> d.items().forEach(it -> removed.remove(it.attractionNo())));
        ItineraryDraft draft = draft(req, region, title, base.mode(), days, issues, new ArrayList<>(warnings), conversationId,
                keepAll, removed);
        save(draft, store);
        return new PipelineResult.Done(draft, changes);
    }

    /** 종류로 부탁한 곳이 하나도 안 들어갔으면 동선에서 가까운 곳을 코드로 넣는다. 못 넣으면 알린다 */
    private static void ensureWants(DraftEditor editor, List<WantFinder.Found> wants, List<String> own) {
        for (WantFinder.Found w : wants) {
            if (w.hits().isEmpty()) {
                own.add("'" + w.want() + "'은(는) 여행지 자료에서 찾지 못했어요");
                continue;
            }
            if (!w.unchecked().isEmpty()) {
                own.add("'" + String.join("·", w.unchecked()) + "' 조건은 자료로 확인하지 못했어요");
            }
            if (editor.addedAny(w) || editor.replaceMeal(w)) {
                continue;
            }
            String meal = editor.mealAlready(w);
            if (meal != null) {
                own.add("식당이 이미 있어요 (" + meal + ")");
            } else if (!editor.addNearest(w.hits(), w.time(), "요청해서 넣은 곳이에요")) {
                own.add(DraftWarnings.notPlaced(w.want()));
                String hint = editor.swapHint(w.hits());
                if (hint != null) {
                    own.add("하루가 꽉 차 있어 " + hint + " 대신이라면 넣을 수 있어요");
                }
            }
        }
    }

    /** 부탁한 구군마다 한 곳 이상 있게 한다. mayReplace 면 넣을 시간이 없을 때 다른 구군의 볼거리와 바꾼다. 빠진 구군이 있으면 false */
    private static boolean ensureGuguns(DraftEditor editor, CandidatePool pool, RegionScope region, List<String> own,
            boolean mayReplace) {
        boolean all = true;
        for (int code : region.multi() ? region.gugunCodes() : List.<Integer>of()) {
            if (!editor.visits(code)) {
                List<CandidatePool.Candidate> there = pool.attractions().stream()
                        .filter(c -> Integer.valueOf(code).equals(c.gugunCode())
                                && c.contentTypeId() != 39 && c.contentTypeId() != 32).toList();
                String name = region.gugunName(code);
                String reason = "요청한 " + name + "에서 들르기 좋은 곳이에요";
                if (!editor.addNearest(there, null, reason)
                        && !(mayReplace && editor.swapNearest(there, c -> editor.onlyOneIn(c.gugunCode()), reason))) {
                    own.add(DraftWarnings.notPlaced(name));
                    all = false;
                }
            }
        }
        return all;
    }

    /** 새로 짠 일정에 부탁한 종류·구군·먹거리가 빠졌으면 더한다. 이미 있는 곳은 건드리지 않는다 */
    private List<ItineraryDraft.Day> ensureRequested(List<ItineraryDraft.Day> days, CandidatePool pool, NormalizedRequest req,
            List<WantFinder.Found> wants, List<String> own) {
        DraftEditor editor = new DraftEditor(days, pool, EditNote.of(null, days.size()), req, List.of()).maxShift(60);
        ensureWants(editor, wants.stream().filter(w -> !w.anyMeal()
                && !editor.contains(w)).toList(), own);
        ensureGuguns(editor, pool, req.region(), own, true);
        editor.tidy(here -> collector.restaurantsNear(req, here));
        if (ItineraryTheme.foodie(req.style())) {
            editor.ensureFood(here -> collector.restaurantsNear(req, here), true);
        }
        own.addAll(editor.warnings());
        List<ItineraryDraft.Day> out = editor.result(null);
        List<ItineraryDraft.Day> dated = new ArrayList<>();
        for (int i = 0; i < out.size(); i++) {
            ItineraryDraft.Day d = days.get(i);
            dated.add(new ItineraryDraft.Day(d.dayNo(), d.date(), d.weather(), out.get(i).items()));
        }
        return dated;
    }

    /** 새 예보가 있으면 새 예보, 없으면 같은 날짜의 기존 날씨를 쓴다. 실내 대안은 새로 넣은 곳에만 고른다 */
    private static List<ItineraryDraft.Day> withWeatherAndAlts(List<ItineraryDraft.Day> days, ItineraryDraft base,
            CandidatePool pool, DraftEditor editor) {
        Set<Integer> inPlan = new java.util.HashSet<>();
        days.forEach(d -> d.items().forEach(it -> inPlan.add(it.attractionNo())));
        List<ItineraryDraft.Day> picked = IndoorAltPicker.repick(days, pool);
        List<ItineraryDraft.Day> out = new ArrayList<>();
        for (int i = 0; i < days.size(); i++) {
            ItineraryDraft.Day d = days.get(i);
            ItineraryDraft.Weather w = d.date() == null || pool.weather() == null ? null : pool.weather().get(d.date());
            if (w == null && d.date() != null) {
                w = base.days().stream().filter(b -> d.date().equals(b.date())).map(ItineraryDraft.Day::weather)
                        .filter(Objects::nonNull).findFirst().orElse(null);
            }
            List<ItineraryDraft.Item> items = new ArrayList<>();
            for (int j = 0; j < d.items().size(); j++) {
                ItineraryDraft.Item it = d.items().get(j);
                if (editor.isNew(it.attractionNo())) {
                    items.add(picked.get(i).items().get(j));
                } else {
                    items.add(it.indoorAlt() != null && inPlan.contains(it.indoorAlt().attractionNo())
                            ? it.withIndoorAlt(null) : it);
                }
            }
            out.add(new ItineraryDraft.Day(d.dayNo(), d.date(), w, items));
        }
        return out;
    }

    /** 아직 쓰지 않은 후보로 하루치만 짠다 (늘어난 날을 AI 가 다 채우지 못했을 때) */
    private List<ItineraryDraft.Item> oneDay(NormalizedRequest req, CandidatePool pool, Set<Integer> used) {
        NormalizedRequest day = new NormalizedRequest(req.region(), req.start(), req.start(), req.people(), req.companions(),
                req.style(), List.of(), null, null, List.of(), req.undated(), req.transport());
        List<ItineraryDraft.Day> days = simpleComposer.compose(day, new CandidatePool(pool.attractions().stream()
                .filter(c -> !used.contains(c.attractionNo())).toList(), List.of(), List.of(), Map.of(), List.of(), List.of()));
        return days == null || days.isEmpty() ? List.of() : days.getFirst().items();
    }

    /** 조건과 장소에서 실제로 달라진 것. 없으면 빈 문자열 */
    private static String changes(NormalizedRequest req, ItineraryDraft base, ItineraryDraft.Region region, int dayCount,
            String edited) {
        List<String> parts = new ArrayList<>();
        if (base.region() != null && !Objects.equals(base.region().name(), region.name())) {
            parts.add("지역 " + base.region().name() + " → " + region.name());
        }
        if (req.people() != base.people()) {
            parts.add("인원 " + base.people() + "명 → " + req.people() + "명");
        }
        if (dayCount != base.days().size()) {
            parts.add("기간 " + base.days().size() + "일 → " + dayCount + "일");
        }
        if (!req.undated() && !(req.start().equals(base.startDate()) && req.end().equals(base.endDate()))) {
            parts.add("날짜 " + (base.startDate() == null ? "미정" : base.startDate() + "~" + base.endDate()) + " → "
                    + req.start() + "~" + req.end());
        }
        if (req.transport() != null && !req.transport().equals(base.transport())) {
            parts.add("이동수단 → " + ("CAR".equals(req.transport()) ? "자동차" : "대중교통"));
        }
        if (req.companions() != null && !req.companions().equals(base.companions())) {
            parts.add("동행 → " + req.companions());
        }
        List<String> newAvoid = req.avoid().stream().filter(a -> base.avoid() == null || !base.avoid().contains(a)).toList();
        if (!newAvoid.isEmpty()) {
            boolean had = base.days().stream().flatMap(d -> d.items().stream())
                    .anyMatch(it -> FoodAvoid.blocks(newAvoid, it.name(), DraftEditor.typeOf(it)));
            parts.add("빼는 음식 " + String.join(", ", newAvoid) + (had ? "" : " (이름으로 보아 해당하는 식당은 원래 없었어요)"));
        }
        if (!edited.isEmpty()) {
            parts.add(edited);
        }
        return String.join(" / ", parts);
    }

    private List<WantFinder.Found> findWants(NormalizedRequest req) {
        List<WantFinder.Found> found = req.wants().isEmpty() ? List.of() : collector.findWants(req);
        return found == null ? List.of() : found;
    }

    /** 새 일정의 AI 후보에 넣을 곳 : 부탁한 종류마다 8곳. 지역 없이 말한 식사는 기본 음식점 후보로 충분하다 */
    private static Map<String, List<CandidatePool.Candidate>> pickWants(List<WantFinder.Found> wants, NormalizedRequest req) {
        Map<String, List<CandidatePool.Candidate>> out = new java.util.LinkedHashMap<>();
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

    /** 한 번 더 짜게 할 이유 : 하루 이동이 한도를 넘거나, 부탁한 구군이 통째로 빠졌을 때. 없으면 null */
    private String retryReason(Validation v, CandidatePool pool, RegionScope region) {
        List<String> reasons = new ArrayList<>();
        if (v.overLimitDay() != null) {
            reasons.add(v.overLimitDay() + "일차 이동이 " + km(v, v.overLimitDay(), pool) + "km로 길어요");
        }
        if (region.multi()) {
            Set<Integer> visited = new java.util.HashSet<>(baseNos(v.days()));
            for (int code : region.gugunCodes()) {
                if (pool.attractions().stream().noneMatch(c -> visited.contains(c.attractionNo())
                        && Integer.valueOf(code).equals(c.gugunCode()))) {
                    reasons.add(region.gugunName(code) + " 장소가 하나도 없어요");
                }
            }
        }
        return reasons.isEmpty() ? null : String.join(", ", reasons);
    }

    private ItineraryDraft draft(NormalizedRequest req, ItineraryDraft.Region region, String title, String mode,
            List<ItineraryDraft.Day> days, List<ItineraryDraft.Issue> issues, List<String> warnings, String conversationId,
            List<String> places, java.util.Collection<Integer> removed) {
        return new ItineraryDraft(UUID.randomUUID().toString(), conversationId, title, region,
                req.undated() ? null : req.start(), req.undated() ? null : req.end(), req.people(),
                req.assumptions() == null ? List.of() : req.assumptions(), mode, days, issues, warnings,
                LocalDateTime.now(clock), req.undated(), req.companions(), req.style(), req.transport(), places, req.avoid(),
                removed.isEmpty() ? null : List.copyOf(removed));
    }

    private void save(ItineraryDraft draft, DraftStore store) {
        store.save(draft);
        ItineraryDraft.Region r = draft.region();
        if (r.gugunCodes() == null) {
            popularRegionService.record(r.sidoCode(), r.gugunCode(), PopularRegionService.AI, null);
        } else {
            r.gugunCodes().forEach(code -> popularRegionService.record(r.sidoCode(), code, PopularRegionService.AI, null));
        }
    }

    private static ItineraryDraft.Region regionOf(RegionScope s) {
        return new ItineraryDraft.Region(s.sidoCode(), s.gugunCode(), s.name(), s.multi() ? s.gugunCodes() : null);
    }

    /** 다음 수정에서 함부로 빼지 않을 이름 : 부탁한 장소 이름과 부탁한 종류로 넣은 곳 중 지금 일정에 있는 것 */
    private static List<String> keepNames(List<String> requested, List<WantFinder.Found> wants, List<ItineraryDraft.Day> days) {
        Set<String> out = new java.util.LinkedHashSet<>();
        for (ItineraryDraft.Day d : days) {
            for (ItineraryDraft.Item it : d.items()) {
                if (ItineraryTheme.requested(requested, it.name())
                        || wants.stream().anyMatch(w -> !w.anyMeal() && w.has(it.attractionNo()))) {
                    out.add(it.name());
                }
            }
        }
        return out.stream().limit(KEEP_NAMES).toList();
    }

    private static NormalizedRequest withAssumptions(NormalizedRequest r, List<String> assumptions) {
        return new NormalizedRequest(r.region(), r.start(), r.end(), r.people(), r.companions(), r.style(), assumptions,
                r.baseDraftId(), r.refineNote(), r.places(), r.undated(), r.transport(), r.wants(), r.avoid());
    }

    private static String names(ItineraryDraft base) {
        return base.days().stream().flatMap(d -> d.items().stream()).map(ItineraryDraft.Item::name)
                .collect(java.util.stream.Collectors.joining(", "));
    }

    private static boolean empty(List<String> list) {
        return list == null || list.isEmpty();
    }

    /** 고치는 중인 초안의 장소 번호 (중복 없이, 나온 순서대로) */
    private static List<Integer> baseNosOf(ItineraryDraft base) {
        if (base == null || base.days() == null) {
            return List.of();
        }
        return baseNos(base.days());
    }

    private static List<Integer> baseNos(List<ItineraryDraft.Day> days) {
        return days.stream().flatMap(d -> d.items().stream()).map(ItineraryDraft.Item::attractionNo).distinct().toList();
    }

    /** AI 수정 때 사용자가 뺀 장소 번호 = 기존 초안 장소 − 새 결과 장소. 기존 초안이 없으면 빈 집합 */
    static Set<Integer> removedNosOf(ItineraryDraft base, List<ItineraryDraft.Day> newDays) {
        Set<Integer> removed = new java.util.HashSet<>(baseNosOf(base));
        if (newDays != null) {
            newDays.stream().flatMap(d -> d.items().stream()).map(ItineraryDraft.Item::attractionNo)
                    .forEach(removed::remove);
        }
        return removed;
    }

    private long km(Validation v, int dayNo, CandidatePool pool) {
        return v.days().stream().filter(d -> d.dayNo() == dayNo).findFirst()
                .map(d -> Math.round(validator.dayKm(d, pool))).orElse(0L);
    }
}
