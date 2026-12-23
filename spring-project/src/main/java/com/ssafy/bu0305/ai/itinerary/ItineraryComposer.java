package com.ssafy.bu0305.ai.itinerary;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.agent.KoreanText;
import com.ssafy.bu0305.ai.config.AiProperties;
import com.ssafy.bu0305.ai.itinerary.CandidatePool.Candidate;
import com.ssafy.bu0305.ai.itinerary.IssueJudge.JudgedIssue;
import com.ssafy.bu0305.ai.prompt.Prompts;
import com.ssafy.bu0305.model.dto.Gugun;
import com.ssafy.bu0305.model.mapper.RegionMapper;
import com.ssafy.bu0305.util.GeoUtil;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** ④ 일정 짜기 : 후보·이슈·날씨를 근거로 LLM 이 날짜별 일정을 만든다. 이름·유형은 후보에서 다시 채운다. */
@Slf4j
@Component
@RequiredArgsConstructor
public class ItineraryComposer {

    /** LLM 구조화 출력 */
    public record Out(List<DayOut> days, List<String> missing) {
    }

    /** 작성 결과 : 날짜별 일정 + 후보에 없어 넣지 못한 요청 장소 이름 */
    public record Composed(List<ItineraryDraft.Day> days, List<String> missing) {
    }

    public record DayOut(int dayNo, List<ItemOut> items) {
    }

    public record ItemOut(int attractionNo, String time, int stayMin, String reason, Integer indoorAltNo,
            Boolean fixedTime) {
    }

    /**
     * 일정 수정 명령. op : ADD | REMOVE | REPLACE | MOVE | TIME, attractionNo 는 기존 일정의 장소, newNo 는 새로 넣을 후보
     */
    public record EditOp(String op, Integer dayNo, Integer attractionNo, Integer newNo, Integer toDayNo, String time,
            Integer stayMin, Boolean fixedTime, String reason) {

        /** "9:00"처럼 온 시각은 "09:00"으로 맞춘다 */
        public EditOp {
            time = time != null && time.trim().matches("\\d:\\d{2}") ? "0" + time.trim() : time;
            reason = KoreanText.orElse(reason, null); // 비면 편집기가 정해 둔 문장을 쓴다
        }
    }

    /** 수정 결과 : 편집 명령 + 느슨하게 할 일차 + 후보에 없어 넣지 못한 요청 장소 이름 + 느슨하게 할 때 남길 대표 명소 번호 */
    public record Edits(List<EditOp> edits, List<Integer> relaxDays, List<String> missing, List<Integer> mustSee) {

        public Edits(List<EditOp> edits, List<Integer> relaxDays, List<String> missing) {
            this(edits, relaxDays, missing, List.of());
        }
    }

    private final ChatClient chatClient;
    private final Prompts prompts;
    private final AiProperties aiProps;
    private final RegionMapper regionMapper;

    public Composed compose(NormalizedRequest req, CandidatePool pool, List<JudgedIssue> issues,
            ItineraryDraft base, String retryReason) {
        if (!aiProps.available()) {
            throw new AiStepException("AI를 사용할 수 없어요");
        }
        Map<Integer, Candidate> byNo = new HashMap<>();
        Map<Integer, String> gugunNames = gugunNames(req.region().sidoCode());
        StringBuilder cands = new StringBuilder();
        for (Candidate c : pool.attractions()) {
            byNo.put(c.attractionNo(), c);
            cands.append(c.attractionNo()).append('|').append(c.name().replace('|', '/')).append('|')
                    .append(ContentTypeLabel.of(c.contentTypeId())).append('|')
                    .append(gugunLabel(c, gugunNames)).append('\n');
        }
        int dayCount = (int) ChronoUnit.DAYS.between(req.start(), req.end()) + 1;
        String request = requestText(req, dayCount) + (pool.wants().isEmpty() ? ""
                : ", 종류로 부탁한 곳: " + wantsText(pool, " / "));
        StringBuilder baseText = new StringBuilder();
        if (base != null && base.days() != null) {
            for (ItineraryDraft.Day d : base.days()) {
                for (ItineraryDraft.Item it : d.items()) {
                    baseText.append(d.dayNo()).append("일차|").append(it.attractionNo()).append('|').append(it.name())
                            .append('|').append(it.time()).append(it.fixedTime() ? " (고정)" : "").append('\n');
                }
            }
        }
        Out out;
        try {
            out = chatClient.prompt()
                    .user(u -> u.text(prompts.itineraryComposer())
                            .param("request", request)
                            .param("candidates", cands.length() == 0 ? "없음" : cands.toString())
                            .param("issues", issuesText(issues))
                            .param("weather", weatherText(req, pool, dayCount))
                            .param("base", baseText.length() == 0 ? "없음" : baseText.toString())
                            .param("retry", retryReason == null || retryReason.isBlank() ? "없음" : retryReason))
                    .call().entity(Out.class);
        } catch (RuntimeException e) {
            log.warn("일정 작성 실패" + ": {}", e.getClass().getSimpleName());
            throw new AiStepException("일정 작성에 실패했어요", e);
        }
        if (out == null || out.days() == null || out.days().isEmpty()) {
            throw new AiStepException("일정 작성 결과가 비어 있어요");
        }
        List<ItineraryDraft.Day> days = new ArrayList<>();
        for (DayOut d : out.days()) {
            if (days.size() >= dayCount) {
                break;
            }
            int dayNo = days.size() + 1;
            List<ItineraryDraft.Item> items = new ArrayList<>();
            if (d != null && d.items() != null) {
                for (ItemOut o : d.items()) {
                    if (o == null) {
                        continue;
                    }
                    Candidate c = byNo.get(o.attractionNo());
                    ItineraryDraft.Alt alt = null;
                    if (o.indoorAltNo() != null && byNo.containsKey(o.indoorAltNo())) {
                        alt = new ItineraryDraft.Alt(o.indoorAltNo(), byNo.get(o.indoorAltNo()).name());
                    }
                    items.add(new ItineraryDraft.Item(items.size() + 1, o.attractionNo(),
                            c == null ? "" : c.name(), c == null ? "" : ContentTypeLabel.of(c.contentTypeId()),
                            o.time(), o.stayMin(), KoreanText.orElse(o.reason(), "일정에 맞춰 들르기 좋은 곳이에요"), alt, null, null, o.fixedTime()));
                }
            }
            days.add(new ItineraryDraft.Day(dayNo, req.start().plusDays(dayNo - 1), null, items));
        }
        return new Composed(days, cleanMissing(out.missing()));
    }

    /** 기존 초안을 고칠 편집 명령만 받는다. 일정에 적용하고 지키는 일은 DraftEditor 가 한다 */
    public Edits edit(NormalizedRequest req, CandidatePool pool, List<JudgedIssue> issues, ItineraryDraft base) {
        if (!aiProps.available()) {
            throw new AiStepException("AI를 사용할 수 없어요");
        }
        int dayCount = (int) ChronoUnit.DAYS.between(req.start(), req.end()) + 1;
        Set<Integer> inBase = new HashSet<>();
        StringBuilder baseText = new StringBuilder();
        for (ItineraryDraft.Day d : base.days()) {
            for (ItineraryDraft.Item it : d.items()) {
                inBase.add(it.attractionNo());
                baseText.append(d.dayNo()).append("일차|").append(it.time()).append(it.fixedTime() ? " (고정)" : "")
                        .append('|').append(it.stayMin()).append('|').append(it.attractionNo()).append('|')
                        .append(it.name().replace('|', '/')).append('|').append(it.contentType()).append('\n');
            }
        }
        for (int d = base.days().size() + 1; d <= dayCount; d++) {
            baseText.append(d).append("일차|비어 있음 (새로 채울 날)\n");
        }
        Map<Integer, String> gugunNames = gugunNames(req.region().sidoCode());
        StringBuilder cands = new StringBuilder();
        for (Candidate c : pool.attractions()) {
            if (!inBase.contains(c.attractionNo())) {
                cands.append(c.attractionNo()).append('|').append(c.name().replace('|', '/')).append('|')
                        .append(ContentTypeLabel.of(c.contentTypeId())).append('|').append(gugunLabel(c, gugunNames))
                        .append('|').append(nearestDay(c, base)).append('\n');
            }
        }
        Edits out;
        try {
            out = chatClient.prompt()
                    .user(u -> u.text(prompts.itineraryEditor())
                            .param("request", requestText(req, dayCount))
                            .param("base", baseText.toString())
                            .param("candidates", cands.length() == 0 ? "없음" : cands.toString())
                            .param("wants", pool.wants().isEmpty() ? "없음" : wantsText(pool, "\n"))
                            .param("issues", issuesText(issues))
                            .param("weather", weatherText(req, pool, dayCount)))
                    .call().entity(Edits.class);
        } catch (RuntimeException e) {
            log.warn("일정 수정 실패: {}", e.getClass().getSimpleName());
            throw new AiStepException("일정 수정에 실패했어요", e);
        }
        if (out == null) {
            throw new AiStepException("일정 수정 결과가 비어 있어요");
        }
        return new Edits(out.edits() == null ? List.of() : out.edits(), out.relaxDays() == null ? List.of() : out.relaxDays(),
                cleanMissing(out.missing()), out.mustSee() == null ? List.of() : out.mustSee());
    }

    /** 후보에서 가장 가까운 기존 방문지가 있는 일차와 거리 */
    private static String nearestDay(Candidate c, ItineraryDraft base) {
        int day = 0;
        double best = Double.MAX_VALUE;
        for (ItineraryDraft.Day d : base.days()) {
            for (ItineraryDraft.Item it : d.items()) {
                double km = it.lat() == null || it.lng() == null ? Double.MAX_VALUE
                        : GeoUtil.km(c.lat(), c.lng(), it.lat(), it.lng());
                if (km < best) {
                    best = km;
                    day = d.dayNo();
                }
            }
        }
        return day == 0 ? "-" : day + "일차 " + Math.round(best) + "km";
    }

    private static String requestText(NormalizedRequest req, int dayCount) {
        String period = req.undated() ? "날짜 미정" : req.start() + " ~ " + req.end();
        return req.region().name() + ", " + period + " (" + dayCount + "일), "
                + req.people() + "명"
                + (req.companions() == null ? "" : ", 동행 " + req.companions())
                + (req.style() == null ? "" : ", 스타일 " + req.style())
                + (req.transport() == null ? "" : ", 이동수단 " + ("TRANSIT".equals(req.transport()) ? "대중교통" : "자동차"))
                + (req.refineNote() == null ? "" : ", 추가 요청: " + req.refineNote())
                + (req.places() == null || req.places().isEmpty() ? ""
                        : ", 꼭 넣을 장소: " + String.join(", ", req.places()))
                + (req.avoid().isEmpty() ? "" : ", 빼야 할 음식: " + String.join(", ", req.avoid()));
    }

    private static String wantsText(CandidatePool pool, String separator) {
        return pool.wants().entrySet().stream()
                .map(w -> w.getKey() + " (후보 " + w.getValue().stream().map(String::valueOf).collect(Collectors.joining(", "))
                        + ")").collect(Collectors.joining(separator));
    }

    private static String issuesText(List<JudgedIssue> issues) {
        StringBuilder iss = new StringBuilder();
        if (issues != null) {
            for (JudgedIssue i : issues) {
                iss.append(i.kind()).append('|').append(i.target()).append('|').append(i.reason()).append('\n');
            }
        }
        return iss.length() == 0 ? "없음" : iss.toString();
    }

    private static String weatherText(NormalizedRequest req, CandidatePool pool, int dayCount) {
        if (req.undated()) {
            return "여행 날짜 미정";
        }
        StringBuilder weather = new StringBuilder();
        for (int i = 0; i < dayCount; i++) {
            LocalDate d = req.start().plusDays(i);
            ItineraryDraft.Weather w = pool.weather() == null ? null : pool.weather().get(d);
            weather.append(i + 1).append("일차 ").append(d).append('|')
                    .append(w == null ? "날씨 정보 없음" : w.summary()).append('\n');
        }
        return weather.toString();
    }

    /** 구군 코드 → 이름 (조회 실패 시 빈 맵) */
    private Map<Integer, String> gugunNames(int sidoCode) {
        Map<Integer, String> names = new HashMap<>();
        try {
            List<Gugun> guguns = regionMapper.selectGuguns(sidoCode);
            if (guguns != null) {
                for (Gugun g : guguns) {
                    names.put(g.getGugunCode(), g.getGugunName());
                }
            }
        } catch (RuntimeException e) {
            log.warn("구군 이름 조회 실패" + ": {}", e.getClass().getSimpleName());
        }
        return names;
    }

    /** 후보 줄의 구군 : 코드로 찾은 이름 → 주소의 시군구 토큰 → "-" */
    static String gugunLabel(Candidate c, Map<Integer, String> names) {
        String name = c.gugunCode() == null ? null : names.get(c.gugunCode());
        if (name != null && !name.isBlank()) {
            return name.replace('|', '/');
        }
        if (c.addr() != null) {
            String[] t = c.addr().trim().split("[ ]+");
            if (t.length >= 2 && t[1].matches(".+[시군구]")) {
                return t[1].replace('|', '/');
            }
        }
        return "-";
    }

    private static List<String> cleanMissing(List<String> missing) {
        if (missing == null) {
            return List.of();
        }
        return missing.stream().filter(m -> m != null && !m.isBlank()).map(String::trim).distinct().toList();
    }
}
