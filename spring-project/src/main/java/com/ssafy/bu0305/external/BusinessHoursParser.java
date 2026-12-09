package com.ssafy.bu0305.external;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 한국관광공사 detailIntro2 원문에서 영업시간·정기 휴무 요일·브레이크타임을 정리·추출한다 (F4·D6).
 */
public final class BusinessHoursParser {

    private static final List<String> WEEK_ORDER = List.of("SUN", "MON", "TUE", "WED", "THU", "FRI", "SAT");
    private static final Map<Character, String> KR_DAY = Map.of(
            '일', "SUN",
            '월', "MON",
            '화', "TUE",
            '수', "WED",
            '목', "THU",
            '금', "FRI",
            '토', "SAT");
    private static final String KR_ORDER = "일월화수목금토";

    private static final Pattern BR_TAG = Pattern.compile("(?i)<br\\s*/?>");
    private static final Pattern HTML_TAG = Pattern.compile("<[^>]+>");
    private static final Pattern MULTI_SPACE = Pattern.compile("[ \\t\\r\\n]+");
    private static final Pattern NO_REST = Pattern.compile("연중\\s*무휴|연중\\s*개방|휴무\\s*없음|^무휴$|^없음$|^-$");

    // 1) "월요일", "화요일" 등 완전한 요일 이름
    private static final Pattern FULL_DAY = Pattern.compile("([일월화수목금토])요일");
    // 2) "월~수", "화-목" 같은 요일 범위 (앞에 한글 음절·숫자가 없는 독립 요일만)
    private static final Pattern RANGE_DAY = Pattern
            .compile("(?<![가-힣0-9])([일월화수목금토])\\s*[~\\-–—]\\s*([일월화수목금토])(?=요일|[\\s,.)·/]|$|휴무|휴관)");
    // 3) "월·화", "월, 화", "월/수/금" 같은 짧은 요일 나열 (앞에 한글 음절·숫자가 없는 독립 요일만)
    private static final Pattern LIST_DAY = Pattern
            .compile("(?<![가-힣0-9])([일월화수목금토](?:\\s*[·,/]\\s*[일월화수목금토])+)(?=요일|[\\s,.)]|$|휴무|휴관)");
    // 4) "매주 월", "매주 화" 등
    private static final Pattern WEEKLY_SHORT = Pattern
            .compile("매주\\s*([일월화수목금토])(?=$|[\\s,.)·/]|휴무|휴관|요일)");
    // 5) "월 휴무", "(월) 휴관" 등 — "월요일·공휴일·당일·1일" 의 "일" 오탐 방지를 위해 앞 한글·숫자 배제
    private static final Pattern SINGLE_BEFORE_REST = Pattern
            .compile("(?<![가-힣0-9])\\(?([일월화수목금토])\\)?\\s*(?:휴무|휴관|정기휴무|정기휴관)");

    // 브레이크타임 추출: 키워드 뒤 30자 안의 시간 범위
    private static final Pattern BREAK_TIME = Pattern.compile(
            "(?i)(?:브레이크\\s*타임|브레이크|break\\s*time|휴게\\s*시간|재료\\s*준비\\s*시간?|준비\\s*시간|중간\\s*휴식)"
                    + "[^0-9]{0,20}(오전|오후)?\\s*(\\d{1,2})(?:\\s*[:시]\\s*(\\d{1,2})?분?)?"
                    + "\\s*[~\\-–—]\\s*(오전|오후)?\\s*(\\d{1,2})(?:\\s*[:시]\\s*(\\d{1,2})?분?)?");

    private BusinessHoursParser() {
    }

    /** HTML 태그·줄바꿈을 정리해 보기 좋은 한 줄 요약으로 만든다 */
    public static String cleanHtml(String raw, int maxLen) {
        if (raw == null) {
            return null;
        }
        String text = BR_TAG.matcher(raw).replaceAll(" / ");
        text = HTML_TAG.matcher(text).replaceAll(" ");
        text = text.replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'");
        text = MULTI_SPACE.matcher(text).replaceAll(" ").strip();
        // 중복 구분자 정리 ("/ /" → "/")
        text = text.replaceAll("(\\s*/\\s*){2,}", " / ").replaceAll("^/\\s*|\\s*/$", "").strip();
        if (text.isEmpty()) {
            return null;
        }
        if (text.codePointCount(0, text.length()) > maxLen) {
            return text.substring(0, text.offsetByCodePoints(0, maxLen)).strip();
        }
        return text;
    }

    /** 휴무일 안내 문자열에서 정기 휴무 요일 코드(SUN~SAT)를 뽑는다 */
    public static List<String> parseClosedDays(String restDate) {
        if (restDate == null || restDate.isBlank()) {
            return List.of();
        }
        String text = restDate.strip();
        if (NO_REST.matcher(text).find()) {
            return List.of();
        }
        Set<String> found = new LinkedHashSet<>();

        Matcher full = FULL_DAY.matcher(text);
        while (full.find()) {
            addKr(found, full.group(1).charAt(0));
        }

        Matcher range = RANGE_DAY.matcher(text);
        while (range.find()) {
            addRange(found, range.group(1).charAt(0), range.group(2).charAt(0));
        }

        Matcher list = LIST_DAY.matcher(text);
        while (list.find()) {
            String seq = list.group(1);
            for (int i = 0; i < seq.length(); i++) {
                addKr(found, seq.charAt(i));
            }
        }

        Matcher weekly = WEEKLY_SHORT.matcher(text);
        while (weekly.find()) {
            addKr(found, weekly.group(1).charAt(0));
        }

        Matcher single = SINGLE_BEFORE_REST.matcher(text);
        while (single.find()) {
            addKr(found, single.group(1).charAt(0));
        }

        if (text.contains("주말 휴무") || text.contains("주말 휴관") || text.contains("토·일 휴무")) {
            found.add("SAT");
            found.add("SUN");
        }
        if (text.contains("평일 휴무") || text.contains("평일 휴관")) {
            found.addAll(List.of("MON", "TUE", "WED", "THU", "FRI"));
        }

        if (found.isEmpty()) {
            return List.of();
        }
        List<String> ordered = new ArrayList<>();
        for (String day : WEEK_ORDER) {
            if (found.contains(day)) {
                ordered.add(day);
            }
        }
        return ordered;
    }

    /** 영업시간·휴무일 문구에서 브레이크타임(HH:mm~HH:mm)을 뽑는다 */
    public static String extractBreakTime(String openHours, String restDate) {
        String hit = matchBreakTime(openHours);
        if (hit != null) {
            return hit;
        }
        return matchBreakTime(restDate);
    }

    /** DB CSV 문자열("MON,TUE") ↔ 요일 목록 변환 */
    public static String toCsv(List<String> days) {
        if (days == null || days.isEmpty()) {
            return null;
        }
        return String.join(",", days);
    }

    public static List<String> fromCsv(String csv) {
        if (csv == null || csv.isBlank()) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (String token : csv.split(",")) {
            String t = token.strip();
            if (WEEK_ORDER.contains(t) && !out.contains(t)) {
                out.add(t);
            }
        }
        return out;
    }

    private static String matchBreakTime(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        Matcher m = BREAK_TIME.matcher(text);
        if (!m.find()) {
            return null;
        }
        int sh = to24Hour(parseInt(m.group(2), -1), m.group(1));
        int sm = parseInt(m.group(3), 0);
        int eh = to24Hour(parseInt(m.group(5), -1), m.group(4) != null ? m.group(4) : m.group(1));
        int em = parseInt(m.group(6), 0);
        if (sh < 0 || sh > 24 || eh < 0 || eh > 24 || sm < 0 || sm > 59 || em < 0 || em > 59) {
            return null;
        }
        // 예: "브레이크타임 3시~5시" 처럼 오후 표시 없이 1~11시로 적힌 경우 오후로 보정
        if (sh >= 1 && sh <= 6 && eh >= 1 && eh <= 9 && eh > sh && m.group(1) == null) {
            sh += 12;
            eh += 12;
        } else if (eh < sh && eh <= 11) {
            eh += 12;
        }
        if (sh * 60 + sm >= eh * 60 + em) {
            return null;
        }
        return String.format("%02d:%02d~%02d:%02d", sh, sm, eh, em);
    }

    private static int to24Hour(int hour, String ampm) {
        if (hour < 0) {
            return -1;
        }
        if ("오후".equals(ampm) && hour >= 1 && hour < 12) {
            return hour + 12;
        }
        if ("오전".equals(ampm) && hour == 12) {
            return 0;
        }
        return hour;
    }

    private static int parseInt(String s, int fallback) {
        if (s == null || s.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static void addKr(Set<String> out, char c) {
        String code = KR_DAY.get(c);
        if (code != null) {
            out.add(code);
        }
    }

    private static void addRange(Set<String> out, char start, char end) {
        int s = KR_ORDER.indexOf(start);
        int e = KR_ORDER.indexOf(end);
        if (s < 0 || e < 0) {
            return;
        }
        int cur = s;
        for (int i = 0; i < 7; i++) {
            addKr(out, KR_ORDER.charAt(cur));
            if (cur == e) {
                break;
            }
            cur = (cur + 1) % 7;
        }
    }
}
