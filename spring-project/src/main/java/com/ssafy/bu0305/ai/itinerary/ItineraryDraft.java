package com.ssafy.bu0305.ai.itinerary;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** 일정 초안 (스펙 5.3). 비회원 초안은 HttpSession 에 담기므로 Serializable 이다. */
public record ItineraryDraft(
        String draftId,
        String conversationId,
        String title,
        Region region,
        LocalDate startDate,
        LocalDate endDate,
        int people,
        List<String> assumptions,
        String mode, // "AI" | "SIMPLE"
        List<Day> days,
        List<Issue> issues,
        List<String> warnings,
        LocalDateTime createdAt,
        boolean undated) implements Serializable {

    /** 식별자만 있는 초안 (저장소 테스트용) */
    public ItineraryDraft(String draftId, String conversationId) {
        this(draftId, conversationId, null, null, null, null, 0, List.of(), null, List.of(), List.of(), List.of(),
                null, false);
    }

    public record Region(int sidoCode, Integer gugunCode, String name) implements Serializable {
    }

    public record Day(int dayNo, LocalDate date, Weather weather, List<Item> items) implements Serializable {
    }

    public record Weather(String summary, String icon) implements Serializable {
    }

    public record Item(int seq, int attractionNo, String name, String contentType, String time, int stayMin,
            String reason, Alt indoorAlt, Double lat, Double lng, Boolean fixedTime) implements Serializable {

        public Item {
            fixedTime = Boolean.TRUE.equals(fixedTime);
        }

        public Item(int seq, int attractionNo, String name, String contentType, String time, int stayMin,
                String reason, Alt indoorAlt, Double lat, Double lng) {
            this(seq, attractionNo, name, contentType, time, stayMin, reason, indoorAlt, lat, lng, false);
        }

        Item scheduled(int seq, String time) {
            return new Item(seq, attractionNo, name, contentType, time, stayMin, reason, indoorAlt, lat, lng, fixedTime);
        }

        Item withIndoorAlt(Alt alt) {
            return new Item(seq, attractionNo, name, contentType, time, stayMin, reason, alt, lat, lng, fixedTime);
        }

        /** 좌표가 없는 기존 호출·테스트용 생성자 */
        public Item(int seq, int attractionNo, String name, String contentType, String time, int stayMin,
                String reason, Alt indoorAlt) {
            this(seq, attractionNo, name, contentType, time, stayMin, reason, indoorAlt, null, null);
        }
    }

    public record Alt(int attractionNo, String name) implements Serializable {
    }

    /** kind: AVOID | RECOMMEND */
    public record Issue(String kind, String target, String reason, Source source) implements Serializable {
    }

    /** type: NEWS | WEATHER */
    public record Source(String type, Integer newsId, String link, String title) implements Serializable {
    }
}
