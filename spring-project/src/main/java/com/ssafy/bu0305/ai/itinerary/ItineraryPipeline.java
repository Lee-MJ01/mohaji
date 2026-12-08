package com.ssafy.bu0305.ai.itinerary;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.chat.DraftStore;
import com.ssafy.bu0305.model.service.PopularRegionService;
import com.ssafy.bu0305.ai.itinerary.DraftValidator.Validation;
import com.ssafy.bu0305.ai.itinerary.IssueJudge.JudgedIssue;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** 요청 정리 → 자료 수집 → 이슈 판단 → 일정 작성 → 검증 → 저장 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ItineraryPipeline {

    public sealed interface PipelineResult
            permits PipelineResult.Done, PipelineResult.NeedDate, PipelineResult.Rejected {

        record Done(ItineraryDraft draft) implements PipelineResult {
        }

        record NeedDate() implements PipelineResult {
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
    private final DraftValidator validator;
    private final Clock clock;
    private final PopularRegionService popularRegionService;

    public PipelineResult run(ItineraryRequest request, String conversationId, DraftStore store,
            StepListener steps) {
        NormalizeResult normalized = normalizer.normalize(request);
        if (normalized instanceof NormalizeResult.NeedDate) {
            return new PipelineResult.NeedDate();
        }
        if (normalized instanceof NormalizeResult.Rejected rejected) {
            return new PipelineResult.Rejected(rejected.message());
        }
        NormalizedRequest req = ((NormalizeResult.Ok) normalized).request();
        int dayCount = (int) ChronoUnit.DAYS.between(req.start(), req.end()) + 1;
        String title = req.region().name() + (dayCount == 1 ? " 당일치기" : " " + (dayCount - 1) + "박 " + dayCount + "일");
        steps.step(title + "로 정리했어요");

        ItineraryDraft base = req.baseDraftId() == null ? null : store.find(req.baseDraftId()).orElse(null);
        if (base != null && !java.util.Objects.equals(base.conversationId(), conversationId)) {
            log.info("다른 대화의 초안은 기준으로 쓰지 않아요");
            base = null; // 모델이 채운 id 로 남의 초안을 읽지 못하게 한다
        }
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
        Validation v = validator.validate(DayRouteOrderer.order(days, pool), judged, pool, req.region());

        if (v.overLimitDay() != null && !simple) {
            int n = v.overLimitDay();
            String reason = n + "일차 이동이 " + km(v, n, pool) + "km로 길어요";
            try {
                ItineraryComposer.Composed retried = composer.compose(req, pool, judged, base, reason);
                v = validator.validate(DayRouteOrderer.order(retried.days(), pool), judged, pool, req.region());
                missing = retried.missing(); // 다시 짠 결과가 기준이다
            } catch (AiStepException e) {
                // 첫 결과를 그대로 쓴다
            }
        }
        if (v.overLimitDay() != null) {
            own.add(v.overLimitDay() + "일차 이동이 길어요");
        }
        steps.step("일정을 점검했어요");

        boolean few = v.days().size() < dayCount || v.days().stream().anyMatch(d -> d.items().size() < MIN_PER_DAY);
        if (few) {
            own.add("후보가 적어 일정이 짧아요");
        }

        List<ItineraryDraft.Day> finalDays = IndoorAltPicker.repick(v.days(), pool);
        Set<String> warnings = DraftWarnings.build(pool.notes(), own, missing, req.places(), pool, finalDays);

        List<ItineraryDraft.Day> filled = new ArrayList<>();
        for (ItineraryDraft.Day d : finalDays) {
            ItineraryDraft.Weather w = pool.weather() == null ? null : pool.weather().get(d.date());
            filled.add(new ItineraryDraft.Day(d.dayNo(), d.date(), w, d.items()));
        }

        RegionScope s = req.region();
        ItineraryDraft draft = new ItineraryDraft(UUID.randomUUID().toString(), conversationId, title,
                new ItineraryDraft.Region(s.sidoCode(), s.gugunCode(), s.name()), req.start(), req.end(),
                req.people(), req.assumptions() == null ? List.of() : req.assumptions(), simple ? "SIMPLE" : "AI",
                filled, v.issues(), new ArrayList<>(warnings), LocalDateTime.now(clock));
        store.save(draft);
        popularRegionService.record(draft.region().sidoCode(), draft.region().gugunCode(), PopularRegionService.AI, null);
        return new PipelineResult.Done(draft);
    }

    /** 고치는 중인 초안의 장소 번호 (중복 없이, 나온 순서대로) */
    private static List<Integer> baseNosOf(ItineraryDraft base) {
        if (base == null || base.days() == null) {
            return List.of();
        }
        return base.days().stream().flatMap(d -> d.items().stream()).map(ItineraryDraft.Item::attractionNo).distinct()
                .toList();
    }

    private long km(Validation v, int dayNo, CandidatePool pool) {
        return v.days().stream().filter(d -> d.dayNo() == dayNo).findFirst()
                .map(d -> Math.round(validator.dayKm(d, pool))).orElse(0L);
    }
}
