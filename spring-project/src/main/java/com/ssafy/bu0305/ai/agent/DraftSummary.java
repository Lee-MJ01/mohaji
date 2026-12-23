package com.ssafy.bu0305.ai.agent;

import java.time.format.DateTimeFormatter;
import java.util.stream.Collectors;

import com.ssafy.bu0305.ai.itinerary.ItineraryDraft;

/** 일정 초안을 한 문단으로 줄인다 (도구 결과와 대화 기억에 쓴다) */
public final class DraftSummary {

    private static final DateTimeFormatter MD = DateTimeFormatter.ofPattern("M/d");
    /** 한 장소를 빠뜨리면 다음 질문에서 그 장소를 모르게 되므로 하루 전체를 담고, 대신 이름을 줄인다 */
    private static final int PER_DAY = 10;
    private static final int NAME_MAX = 15;

    private DraftSummary() {
    }

    /** "[초안 {draftId}] 부산 12/20~12/22, 2명, 자동차, 1일차 해운대·광안리, 2일차 …" */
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
        if (d.people() > 0) {
            sb.append(", ").append(d.people()).append("명");
        }
        if (d.transport() != null) {
            sb.append(", ").append("CAR".equals(d.transport()) ? "자동차" : "대중교통");
        }
        if (d.days() != null) {
            boolean multi = d.multiCity();
            for (ItineraryDraft.Day day : d.days()) {
                String names = day.items() == null ? "" : day.items().stream().limit(PER_DAY)
                        .map(it -> shortName(it.name())).collect(Collectors.joining("·"));
                sb.append(", ").append(day.dayNo()).append("일차");
                if (multi) {
                    String tag = dayTag(d, day.dayNo());
                    if (!tag.isEmpty()) {
                        sb.append('(').append(tag).append(')');
                    }
                }
                sb.append(' ').append(names);
            }
        }
        return sb.toString();
    }

    /** 여러 도시 초안의 일차 앞 괄호 표기: "부산, 08:00 KTX" 또는 "서울" */
    private static String dayTag(ItineraryDraft d, int dayNo) {
        int idx = dayNo - 1;
        String city = d.dayRegions() != null && idx >= 0 && idx < d.dayRegions().size()
                ? d.dayRegions().get(idx).name() : "";
        ItineraryDraft.Move move = d.moves() == null ? null : d.moves().stream()
                .filter(m -> m.dayNo() == dayNo).findFirst().orElse(null);
        if (move == null) {
            return city == null ? "" : city;
        }
        String ride = shortRide(move);
        if (city == null || city.isBlank()) {
            return ride;
        }
        return ride.isEmpty() ? city : city + ", " + ride;
    }

    private static String shortRide(ItineraryDraft.Move m) {
        String label = m.carrier() != null && !m.carrier().isBlank() ? m.carrier() : modeLabel(m.mode());
        if (m.estimated()) {
            return label + " 어림";
        }
        return m.depTime() != null && !m.depTime().isBlank() ? m.depTime() + " " + label : label;
    }

    private static String modeLabel(String mode) {
        if (mode == null) {
            return "대중교통";
        }
        return switch (mode) {
            case "TRAIN" -> "열차";
            case "EXPRESS" -> "고속버스";
            case "INTERCITY" -> "시외버스";
            case "AIR" -> "비행기";
            case "CAR" -> "자동차";
            default -> "대중교통";
        };
    }

    /** 괄호 설명("(부산 국가지질공원)")을 떼고 긴 이름은 자른다 */
    private static String shortName(String name) {
        String plain = name == null ? "" : name.replaceAll("\\s*[(\\[][^)\\]]*[)\\]]", "").trim();
        plain = plain.isEmpty() && name != null ? name : plain;
        return plain.length() <= NAME_MAX ? plain : plain.substring(0, NAME_MAX);
    }
}
