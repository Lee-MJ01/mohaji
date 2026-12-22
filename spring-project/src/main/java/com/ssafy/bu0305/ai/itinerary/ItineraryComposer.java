package com.ssafy.bu0305.ai.itinerary;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.ai.config.AiProperties;
import com.ssafy.bu0305.ai.itinerary.CandidatePool.Candidate;
import com.ssafy.bu0305.ai.itinerary.IssueJudge.JudgedIssue;
import com.ssafy.bu0305.ai.prompt.Prompts;
import com.ssafy.bu0305.model.dto.Gugun;
import com.ssafy.bu0305.model.mapper.RegionMapper;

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
        StringBuilder weather = new StringBuilder();
        for (int i = 0; !req.undated() && i < dayCount; i++) {
            LocalDate d = req.start().plusDays(i);
            ItineraryDraft.Weather w = pool.weather() == null ? null : pool.weather().get(d);
            weather.append(i + 1).append("일차 ").append(d).append('|')
                    .append(w == null ? "날씨 정보 없음" : w.summary()).append('\n');
        }
        StringBuilder iss = new StringBuilder();
        if (issues != null) {
            for (JudgedIssue i : issues) {
                iss.append(i.kind()).append('|').append(i.target()).append('|').append(i.reason()).append('\n');
            }
        }
        String period = req.undated() ? "날짜 미정" : req.start() + " ~ " + req.end();
        String request = req.region().name() + ", " + period + " (" + dayCount + "일), "
                + req.people() + "명"
                + (req.companions() == null ? "" : ", 동행 " + req.companions())
                + (req.style() == null ? "" : ", 스타일 " + req.style())
                + (req.transport() == null ? "" : ", 이동수단 " + ("TRANSIT".equals(req.transport()) ? "대중교통" : "자동차"))
                + (req.refineNote() == null ? "" : ", 추가 요청: " + req.refineNote())
                + (req.places() == null || req.places().isEmpty() ? ""
                        : ", 꼭 넣을 장소: " + String.join(", ", req.places()));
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
                            .param("issues", iss.length() == 0 ? "없음" : iss.toString())
                            .param("weather", req.undated() ? "여행 날짜 미정" : weather.toString())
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
                            o.time(), o.stayMin(), o.reason(), alt, null, null, o.fixedTime()));
                }
            }
            days.add(new ItineraryDraft.Day(dayNo, req.start().plusDays(dayNo - 1), null, items));
        }
        return new Composed(days, cleanMissing(out.missing()));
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
