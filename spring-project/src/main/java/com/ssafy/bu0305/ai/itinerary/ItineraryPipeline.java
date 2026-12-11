package com.ssafy.bu0305.ai.itinerary;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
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

        record Done(ItineraryDraft draft) implements PipelineResult {
        }

        record Rejected(String message) implements PipelineResult {
        }
    }

    private static final int MIN_PER_DAY = 3;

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
        ItineraryDraft base = request.baseDraftId() == null ? null : store.find(request.baseDraftId()).orElse(null);
        if (base != null && !Objects.equals(base.conversationId(), conversationId)) {
            log.info("다른 대화의 초안은 기준으로 쓰지 않아요");
            base = null;
        }
        NormalizeResult normalized = normalizer.normalize(withBaseDefaults(request, base));
        if (normalized instanceof NormalizeResult.Rejected rejected) {
            return new PipelineResult.Rejected(rejected.message());
        }
        NormalizedRequest req = ((NormalizeResult.Ok) normalized).request();
        int dayCount = (int) ChronoUnit.DAYS.between(req.start(), req.end()) + 1;
        String title = req.region().name() + (dayCount == 1 ? " 당일치기" : " " + (dayCount - 1) + "박 " + dayCount + "일");
        steps.step(title + "로 정리했어요");

        List<Integer> baseNos = baseNosOf(base);

        CandidatePool pool = collector.collect(req, baseNos, steps);

        List<JudgedIssue> judged;
        try {
            judged = judge.judge(req, pool);
        } catch (AiStepException e) {
            judged = List.of();
        }
        steps.step("통제·행사 소식을 확인했어요");

        steps.step("동선을 짜고 있어요");
        List<String> own = new ArrayList<>();
        boolean simple = false;
        List<ItineraryDraft.Day> days;
        List<String> missing = List.of();
        try {
            ItineraryComposer.Composed composed = composer.compose(req, pool, judged, base, null);
            days = composed.days();
            missing = composed.missing();
        } catch (AiStepException e) {
            simple = true;
            days = simpleComposer.compose(req, pool);
            own.add("간단 모드로 만들었어요");
        }
        Routed routed = routePlanner.plan(days, req, pool, judged, removedNosOf(base, days));
        Validation v = validator.validate(routed.days(), judged, routed.pool(), req.region());

        if (v.overLimitDay() != null && !simple) {
            int n = v.overLimitDay();
            String reason = n + "일차 이동이 " + km(v, n, routed.pool()) + "km로 길어요";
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

        List<ItineraryDraft.Day> finalDays = IndoorAltPicker.repick(v.days(), routed.pool());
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

        RegionScope s = req.region();
        ItineraryDraft draft = new ItineraryDraft(UUID.randomUUID().toString(), conversationId, title,
                new ItineraryDraft.Region(s.sidoCode(), s.gugunCode(), s.name()),
                req.undated() ? null : req.start(), req.undated() ? null : req.end(),
                req.people(), req.assumptions() == null ? List.of() : req.assumptions(), simple ? "SIMPLE" : "AI",
                filled, v.issues(), new ArrayList<>(warnings), LocalDateTime.now(clock), req.undated());
        store.save(draft);
        popularRegionService.record(draft.region().sidoCode(), draft.region().gugunCode(), PopularRegionService.AI, null);
        return new PipelineResult.Done(draft);
    }

    /** 날짜 미정 초안을 수정할 땐 날짜를 추측하지 않고, 새 기간이 없으면 기존 일차 수를 쓴다. */
    private static ItineraryRequest withBaseDefaults(ItineraryRequest request, ItineraryDraft base) {
        if (base == null || !base.undated()) {
            return request;
        }
        String region = request.region();
        if ((region == null || region.isBlank()) && base.region() != null) {
            region = base.region().name();
        }
        Integer nights = request.nights();
        if (nights == null && base.days() != null && !base.days().isEmpty()) {
            nights = base.days().size() - 1;
        }
        return new ItineraryRequest(region, request.startDate(), request.endDate(), request.people(), request.companions(),
                request.style(), request.baseDraftId(), request.refineNote(), request.places(), nights, request.transport());
    }

    /** 고치는 중인 초안의 장소 번호 (중복 없이, 나온 순서대로) */
    private static List<Integer> baseNosOf(ItineraryDraft base) {
        if (base == null || base.days() == null) {
            return List.of();
        }
        return base.days().stream().flatMap(d -> d.items().stream()).map(ItineraryDraft.Item::attractionNo).distinct()
                .toList();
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
