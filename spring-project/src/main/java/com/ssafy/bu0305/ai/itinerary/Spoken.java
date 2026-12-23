package com.ssafy.bu0305.ai.itinerary;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * 고쳐 달라는 요청에서 AI 가 넘긴 값 중 사용자가 이번에 실제로 말한 것만 남긴다. 나머지는 비워 기존 초안 값을 잇는다.
 * ("첫날 저녁에 먹을 데도 넣어줘"를 당일 여행으로 넘겨 2·3일차가 사라진 일이 있었다)
 */
final class Spoken {

    /** 기간·날짜 이야기. "첫날", "2일차", "하루에 너무 많아"는 아니다 */
    private static final Pattern PERIOD = Pattern.compile("\\d\\s*박|\\d\\s*일(?!\\s*(?:차|째))|당일|무박|하루(?!에|\\s?종일)|이틀|사흘|나흘|[한두세네]\\s?밤|한\\s?박"
            + "|늘려|늘리|늘릴|연장|기간|날짜|\\d\\s*/\\s*\\d|\\d\\s*월|주말|오늘|내일|모레|[월화수목금토일]요일|(?:이번|다음|담)\\s?(?:주|달)|연휴|연말|연초|방학|휴가"
            + "|날\\s*(?:은|는|을|를)?\\s*(?:통째로|전부|다|아예)?\\s*(?:빼|없애|삭제|취소)");
    private static final Pattern NIGHTS = Pattern.compile("(\\d{1,2})\\s*박(?![가-힣]{0,1}물)");
    private static final Pattern ONE_DAY = Pattern.compile("(?:당일치기|당일\\s?(?:코스|여행|일정)|무박|하루\\s?(?:코스|일정|여행|만에))(?!\\s?(?:말고|대신))");
    private static final Pattern TRANSPORT = Pattern.compile("차로|차\\s|자차|자가용|렌트|렌터|운전|드라이브|택시|뚜벅|걸어|도보|대중교통|지하철|전철|버스|기차|열차|KTX|ktx");
    private static final Pattern FAMILY = Pattern.compile("엄마|아빠|동생|언니|누나|오빠|형이랑|할머니|할아버지|아들|딸|아기|동기|동료|단체|모임|\\d\\s*명|명이");
    private static final Pattern REBUILD = Pattern.compile("처음부터|다시\\s?(?:짜|만들|해)|새로|전부|싹|완전히|통째로|갈아엎|다른\\s?(?:일정|코스|느낌|스타일)|마음에\\s?안|맘에\\s?안|별로");
    /** 여러 도시 오가는 흐름을 말했는지 */
    private static final Pattern MULTI_CITY_CUE = Pattern.compile("왔다\\s?갔다|오가|돌아오|돌아가|들렀다");
    /** 앞 질문에 대한 짧은 대답이면 AI 가 정리한 고칠 내용까지 사용자의 말로 본다 */
    private static final Pattern REPLY = Pattern.compile("^(?:응|어|네|넵|예|그래|좋아|ㅇㅇ|ㅇㅋ|오케이|ok|그렇게|그걸로|\\d+번)");
    private static final int REPLY_LENGTH = 20;

    private Spoken() {
    }

    /** message 가 없으면(이전 호출·테스트) 그대로 둔다 */
    static ItineraryRequest only(ItineraryRequest r, ItineraryDraft base, String message) {
        if (message == null || message.isBlank()) {
            return r;
        }
        String text = message.trim();
        String said = words(message, r.refineNote());
        boolean period = PERIOD.matcher(said).find();
        boolean people = EditNote.mentionsPeople(said) || FAMILY.matcher(said).find();
        boolean rebuild = Boolean.TRUE.equals(r.rebuild()) && REBUILD.matcher(said).find();
        List<String> dayRegions = dayRegions(r.dayRegions(), base, said) ? r.dayRegions() : null;
        return new ItineraryRequest(region(r.region(), base, said) ? r.region() : null,
                period ? r.startDate() : null, period ? r.endDate() : null, people ? r.people() : null,
                people ? r.companions() : null, style(r.style(), said) ? r.style() : null, r.baseDraftId(),
                BaseDraft.blank(r.refineNote()) ? text : r.refineNote(), r.places(), period ? r.nights() : null,
                TRANSPORT.matcher(said + " ").find() ? r.transport() : null, r.wants(), r.avoid(), rebuild ? true : null,
                dayRegions);
    }

    /** AI 가 넘긴 dayRegions 는 사용자가 새 도시 이름을 말했거나 왔다갔다·돌아오 등의 말이 있을 때만 믿는다 */
    static boolean dayRegions(List<String> dayRegions, ItineraryDraft base, String said) {
        if (dayRegions == null || dayRegions.isEmpty()) {
            return false;
        }
        if (said == null || said.isBlank()) {
            return true;
        }
        if (MULTI_CITY_CUE.matcher(said).find()) {
            return true;
        }
        String had = base == null || base.region() == null ? "" : Objects.toString(base.region().name(), "");
        boolean wasMulti = base != null && base.multiCity();
        for (String entry : dayRegions) {
            if (entry == null || entry.isBlank()) {
                continue;
            }
            for (String raw : entry.split("[\\s,/·]+")) {
                if (mentionsToken(said, raw) && (wasMulti || !mentionsToken(had, raw))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 문장에 지역 토큰(또는 짧은 별칭)이 들어 있는지 */
    static boolean mentionsToken(String text, String raw) {
        if (text == null || text.isBlank() || raw == null || raw.isBlank()) {
            return false;
        }
        String token = stem(raw);
        if (token.length() >= 2 && text.contains(token)) {
            return true;
        }
        String alias = shortAlias(raw.trim());
        return alias != null && text.contains(alias);
    }

    private static String shortAlias(String t) {
        return switch (t) {
            case "경상남도" -> "경남";
            case "경상북도" -> "경북";
            case "충청남도" -> "충남";
            case "충청북도" -> "충북";
            case "전라남도" -> "전남";
            case "전라북도", "전북특별자치도" -> "전북";
            default -> null;
        };
    }

    /** "당일치기", "2박 3일"처럼 기간을 또렷이 말했으면 AI 가 넘긴 기간보다 그 말을 따른다 */
    static ItineraryRequest period(ItineraryRequest r, String message) {
        Integer nights = nights(message);
        return nights == null ? r : r.withNights(nights);
    }

    /** 말한 박 수(당일 0). 말하지 않았거나 여러 기간을 말했으면 null */
    static Integer nights(String message) {
        String text = message == null ? "" : message;
        List<Integer> said = NIGHTS.matcher(text).results().map(m -> Integer.valueOf(m.group(1))).distinct().toList();
        if (!said.isEmpty()) {
            return said.size() == 1 ? said.getFirst() : null;
        }
        return ONE_DAY.matcher(text).find() ? 0 : null;
    }

    /** 이번에 한 말. "응 그렇게 해줘" 같은 짧은 대답이면 AI 가 정리한 고칠 내용을 붙이고, 말을 모르면 고칠 내용만 쓴다 */
    static String words(String message, String note) {
        if (message == null || message.isBlank()) {
            return note == null ? "" : note;
        }
        String text = message.trim();
        return note != null && text.length() <= REPLY_LENGTH && REPLY.matcher(text).find() ? text + " " + note : text;
    }

    /** 말한 지역 이름이 하나라도 들어 있거나 넓혀 달라는 말일 때만 새 지역으로 본다 */
    static boolean region(String region, ItineraryDraft base, String said) {
        if (BaseDraft.blank(region) || base.region() == null) {
            return true;
        }
        String had = Objects.toString(base.region().name(), "");
        return said.contains("전체") || said.contains("전역") || said.contains("넓")
                || Arrays.stream(region.split("[\\s,/·]+")).map(Spoken::stem)
                        .anyMatch(t -> t.length() >= 2 && said.contains(t) && !had.contains(t))
                || Arrays.stream(region.split("[\\s,/·]+")).map(Spoken::stem).allMatch(had::contains);
    }

    private static boolean style(String style, String said) {
        return !BaseDraft.blank(style) && (EditNote.isEase(style)
                || Arrays.stream(style.split("[\\s,/·]+")).anyMatch(t -> t.length() >= 2 && said.contains(t.substring(0, 2))));
    }

    /** "강릉시" → "강릉", "경상남도" 같은 시도 이름은 앞 두 글자 */
    static String stem(String token) {
        if (token == null) {
            return "";
        }
        if (token.matches(".*(?:특별시|광역시|특별자치도|특별자치시|도)$")) {
            return token.substring(0, Math.min(2, token.length()));
        }
        return token.length() >= 3 && token.matches(".*[시군구]$") ? token.substring(0, token.length() - 1) : token;
    }
}
