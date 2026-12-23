package com.ssafy.bu0305.ai.itinerary;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 일정 초안 (스펙 5.3). 비회원 초안은 HttpSession 에 담기므로 Serializable 이다.
 * companions 부터는 나중에 더한 칸이라 예전에 저장한 초안에서는 null 이다. places 는 사용자가 부탁해 넣은 장소 이름,
 * avoid 는 빼 달라고 한 음식 종류, removed 는 빼 달라고 한 장소 번호 (다음 수정에서 이어받아 다시 넣지 않는다)
 */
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
        boolean undated,
        String companions,
        String style,
        String transport,
        List<String> places,
        List<String> avoid,
        List<Integer> removed,
        List<Region> dayRegions,
        List<Move> moves) implements Serializable {

    public ItineraryDraft(String draftId, String conversationId, String title, Region region, LocalDate startDate,
            LocalDate endDate, int people, List<String> assumptions, String mode, List<Day> days, List<Issue> issues,
            List<String> warnings, LocalDateTime createdAt, boolean undated, String companions, String style,
            String transport, List<String> places, List<String> avoid, List<Integer> removed) {
        this(draftId, conversationId, title, region, startDate, endDate, people, assumptions, mode, days, issues,
                warnings, createdAt, undated, companions, style, transport, places, avoid, removed, null, null);
    }

    public ItineraryDraft(String draftId, String conversationId, String title, Region region, LocalDate startDate,
            LocalDate endDate, int people, List<String> assumptions, String mode, List<Day> days, List<Issue> issues,
            List<String> warnings, LocalDateTime createdAt, boolean undated) {
        this(draftId, conversationId, title, region, startDate, endDate, people, assumptions, mode, days, issues,
                warnings, createdAt, undated, null, null, null, null, null, null, null, null);
    }

    /** 식별자만 있는 초안 (저장소 테스트용) */
    public ItineraryDraft(String draftId, String conversationId) {
        this(draftId, conversationId, null, null, null, null, 0, List.of(), null, List.of(), List.of(), List.of(),
                null, false);
    }

    /** 일차 내용만 바꾼 사본 (여러 도시 정보·이동편 유지) */
    ItineraryDraft withDays(List<Day> newDays) {
        return new ItineraryDraft(draftId, conversationId, title, region, startDate, endDate, people, assumptions, mode,
                newDays, issues, warnings, createdAt, undated, companions, style, transport, places, avoid, removed,
                dayRegions, moves);
    }

    /** 서로 다른 시도가 2곳 이상인 여러 도시 초안인지 */
    public boolean multiCity() {
        return dayRegions != null && dayRegions.stream().map(Region::sidoCode).distinct().count() >= 2;
    }

    /** 도시 사이 이동편 (다음 도시 첫날 아침). mode 는 PlanTransit.MODES 값, 시각은 "HH:mm" */
    public record Move(int dayNo, String from, String to, String mode, String carrier, String vehicleNo,
            String depId, String depName, String arrId, String arrName, String depTime, String arrTime,
            Integer minutes, Integer fare, boolean estimated, boolean reference) implements Serializable {

        /** 도착 시각 + 여유(열차·버스·어림 30분, 비행기 60분, 자동차 0분)를 5분 단위로 올린 값(분) */
        public int openFrom() {
            int arr = ItineraryRoutePlanner.minutes(arrTime, -1);
            if (arr < 0) {
                int dep = ItineraryRoutePlanner.minutes(depTime, 9 * 60);
                arr = dep + (minutes != null && minutes > 0 ? minutes : 60);
            }
            int buffer = "CAR".equals(mode) ? 0 : "AIR".equals(mode) ? 60 : 30;
            int total = arr + buffer;
            return ((total + 4) / 5) * 5;
        }
    }

    /** gugunCodes 는 여러 구군 여행일 때만 있다 (그때 gugunCode 는 null) */
    public record Region(int sidoCode, Integer gugunCode, String name, List<Integer> gugunCodes) implements Serializable {
        public Region(int sidoCode, Integer gugunCode, String name) {
            this(sidoCode, gugunCode, name, null);
        }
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
