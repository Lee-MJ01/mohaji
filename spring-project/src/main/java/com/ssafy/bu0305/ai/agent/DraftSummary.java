package com.ssafy.bu0305.ai.agent;

import java.time.format.DateTimeFormatter;
import java.util.stream.Collectors;

import com.ssafy.bu0305.ai.itinerary.ItineraryDraft;

/** 일정 초안을 한 문단으로 줄인다 (도구 결과와 대화 기억에 쓴다) */
public final class DraftSummary {

    private static final DateTimeFormatter MD = DateTimeFormatter.ofPattern("M/d");
    private static final int PER_DAY = 4;

    private DraftSummary() {
    }

    /** "[초안 {draftId}] 부산 12/20~12/22, 1일차 해운대·광안리, 2일차 …" */
    public static String of(ItineraryDraft d) {
        StringBuilder sb = new StringBuilder("[초안 ").append(d.draftId()).append("]");
        if (d.undated() && d.region() != null) {
            sb.append(' ').append(d.region().name());
        } else if (d.title() != null) {
            sb.append(' ').append(d.title());
        }
        if (d.startDate() != null && d.endDate() != null) {
            sb.append(' ').append(d.startDate().format(MD)).append('~').append(d.endDate().format(MD));
        } else if (d.undated()) {
            int days = d.days() == null ? 0 : d.days().size();
            sb.append(" 날짜 미정");
            if (days > 0) {
                sb.append(days == 1 ? " 당일" : " " + (days - 1) + "박 " + days + "일");
            }
        }
        if (d.days() != null) {
            for (ItineraryDraft.Day day : d.days()) {
                String names = day.items() == null ? "" : day.items().stream().limit(PER_DAY)
                        .map(ItineraryDraft.Item::name).collect(Collectors.joining("·"));
                sb.append(", ").append(day.dayNo()).append("일차 ").append(names);
            }
        }
        return sb.toString();
    }
}
