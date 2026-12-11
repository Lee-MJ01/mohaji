package com.ssafy.bu0305.ai.itinerary;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.PlanItem;
import com.ssafy.bu0305.model.dto.PlanRequest;

/** 일정 초안(ItineraryDraft)을 여행 계획 저장 요청(PlanRequest)으로 바꾼다. 순수 변환이라 외부 호출이 없다 */
public final class DraftPlanConverter {

    static final int TITLE_MAX = 100;
    static final int PLAN_MEMO_MAX = 1000;
    static final int ITEM_MEMO_MAX = 300;
    static final String DEFAULT_TITLE = "AI 추천 여행";
    static final String PLAN_MEMO_HEAD = "AI 도우미가 만든 일정이에요.";

    private DraftPlanConverter() {
    }

    public static PlanRequest toRequest(ItineraryDraft draft, LocalDate startDate) {
        return toRequest(draft, startDate, null);
    }

    public static PlanRequest toRequest(ItineraryDraft draft, LocalDate startDate, String planTitle) {
        LocalDate endDate = draft.endDate();
        if (draft.undated()) {
            if (startDate == null) {
                throw ApiException.badRequest("언제 떠나는지 골라 주세요.");
            }
        } else if (draft.startDate() == null || endDate == null) {
            throw ApiException.badRequest("날짜가 정해지지 않은 일정은 저장할 수 없어요.");
        }
        if (startDate != null && startDate.isBefore(LocalDate.now(ZoneId.of("Asia/Seoul")))) {
            throw ApiException.badRequest("지난 날짜는 고를 수 없어요.");
        }
        List<PlanItem> items = items(draft);
        if (items.isEmpty()) {
            throw ApiException.badRequest("담긴 장소가 없어 저장할 수 없어요.");
        }
        if (startDate == null) {
            startDate = draft.startDate();
        } else {
            long nights = draft.undated() ? draft.days().size() - 1L
                    : ChronoUnit.DAYS.between(draft.startDate(), endDate);
            endDate = startDate.plusDays(nights);
        }
        PlanRequest req = new PlanRequest();
        String customTitle = blankToNull(planTitle);
        if (customTitle != null && customTitle.length() > TITLE_MAX) {
            throw ApiException.badRequest("제목은 100자까지예요.");
        }
        req.setTitle(customTitle == null ? title(draft) : customTitle);
        req.setStartDate(startDate);
        req.setEndDate(endDate);
        req.setIsPublic(false);
        req.setRegions(new ArrayList<>());
        req.setTransits(new ArrayList<>());
        req.setBudget(null);
        req.setMemo(planMemo(draft));
        req.setItems(items);
        return req;
    }

    private static String title(ItineraryDraft draft) {
        String t = blankToNull(draft.title());
        if (t == null && draft.region() != null) {
            String name = blankToNull(draft.region().name());
            if (name != null) {
                t = name + " 여행";
            }
        }
        return cut(t == null ? DEFAULT_TITLE : t, TITLE_MAX);
    }

    private static String planMemo(ItineraryDraft draft) {
        StringBuilder sb = new StringBuilder(PLAN_MEMO_HEAD);
        if (draft.people() > 0) {
            sb.append("\n인원 ").append(draft.people()).append("명");
        }
        if (draft.assumptions() != null) {
            for (String a : draft.assumptions()) {
                if (a != null && !a.isBlank() && !RequestNormalizer.UNDATED_ASSUMPTION.equals(a)) {
                    sb.append("\n- ").append(a.strip());
                }
            }
        }
        return cut(sb.toString(), PLAN_MEMO_MAX);
    }

    private static List<PlanItem> items(ItineraryDraft draft) {
        List<PlanItem> out = new ArrayList<>();
        if (draft.days() == null) {
            return out;
        }
        List<ItineraryDraft.Day> days = draft.days().stream().filter(d -> d != null)
                .sorted(Comparator.comparingInt(ItineraryDraft.Day::dayNo)).toList();
        for (ItineraryDraft.Day day : days) {
            if (day.items() == null) {
                continue;
            }
            List<ItineraryDraft.Item> sorted = day.items().stream().filter(i -> i != null)
                    .sorted(Comparator.comparingInt(ItineraryDraft.Item::seq)).toList();
            for (ItineraryDraft.Item it : sorted) {
                if (it.attractionNo() <= 0) {
                    continue;
                }
                PlanItem p = new PlanItem();
                p.setDayNo(day.dayNo());
                p.setAttractionNo(it.attractionNo());
                // visitTime 은 넣지 않는다 : 편집기가 '고정 도착 시각'으로 보고 이동 시간과 어긋나면 늦음 경고를 낸다.
                // 시각은 하루 시작 + 머무는 시간 + 이동 시간으로 화면이 계산한다.
                p.setStayMinutes(it.stayMin() >= 1 && it.stayMin() <= 1440 ? it.stayMin() : null);
                p.setMemo(itemMemo(it));
                out.add(p);
            }
        }
        return out;
    }

    private static String itemMemo(ItineraryDraft.Item it) {
        StringBuilder sb = new StringBuilder(it.reason() == null ? "" : it.reason().strip());
        if (it.indoorAlt() != null && blankToNull(it.indoorAlt().name()) != null) {
            sb.append(" (비 오면: ").append(it.indoorAlt().name().strip()).append(")");
        }
        return blankToNull(cut(sb.toString().strip(), ITEM_MEMO_MAX));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    private static String cut(String s, int max) {
        return s.codePointCount(0, s.length()) <= max ? s : s.substring(0, s.offsetByCodePoints(0, max));
    }
}
