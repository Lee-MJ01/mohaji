package com.ssafy.bu0305.ai.itinerary;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 고칠 내용 문장에서 코드로 확인할 수 있는 뜻만 읽는다 : 어느 날을 말했는지, 그날을 느슨하게 해 달라는지, 빼 달라는 말이 있는지.
 * AI 편집 명령이 말하지 않은 날·장소를 건드리면 이 값으로 막는다.
 */
final class EditNote {

    private static final Pattern DAY = Pattern.compile("(첫|둘|두|셋|세|넷|네|다섯|여섯|일곱)\\s*(?:번)?째?\\s*날|이튿날|마지막\\s*날"
            + "|((?:\\d{1,2}\\s*(?:일차)?\\s*(?:,|~|-|·|와|과|랑|및)\\s*)*\\d{1,2})\\s*일\\s*(?:차|째)");
    private static final List<String> ORDER = List.of("첫", "둘", "셋", "넷", "다섯", "여섯", "일곱");
    /** 느슨하게 해 달라는 말. "너무 널널한데 더 채워 줘", "빡세게 짜 줘", "1박 2일로 줄여 줘"는 아니다 */
    private static final Pattern EASE = Pattern.compile("널널(?!한데|하니|해서|하네)|널럴(?!한데)|여유롭|여유로운|여유\\s?있게|여유(?:가|도)?\\s?없|여유를"
            + "|느긋|느슨|헐렁|쉬엄|한가(?:하게|롭게)|너무\\s?(?:빡|타이트|힘들)|(?:일정|장소|코스|곳|데)(?:이|가|은|는)?\\s*너무\\s?많|빡(?:세|센|셌|셀)(?!게)|빡빡(?!하게)|타이트(?!하게)|덜\\s?(?:빡|힘)"
            + "|(?:장소|일정|곳|코스|관광지|개수)[^,.0-9]{0,10}줄(?:여|이)");
    /** AI 가 고른 '느슨하게 할 날'을 믿어도 되는 말 */
    private static final Pattern MAYBE_EASE = Pattern
            .compile("널|여유|천천히|느리|쉬|쉴|휴식|힘들|피곤|지치|바쁘|빠듯|촉박|많|줄여|줄이|덜|적게|한가|느긋|부담|무리|빡|타이트|벅차");
    private static final Pattern REMOVE = Pattern.compile("빼|뺄|제외|삭제|없애|지워|지우|취소|말고|대신|바꿔|바꾸|바꿀|변경|교체|줄여|줄이"
            + "|안\\s?가|못\\s?가|안\\s?먹|못\\s?먹|싫|별로|가\\s?봤|다녀|알레르기|알러지|비워");
    private static final Pattern ADD_ONLY = Pattern.compile("넣|추가|들르|들러|채워|채우");
    private static final Pattern ADD = Pattern.compile("추가|넣|더|들르|들러|들렀|가고|가자|갈래|포함|채워|채우|먹|볼|보고|대신|바꿔|바꾸|교체|변경|말고");
    private static final Pattern MORE = Pattern.compile("(?:하나|한\\s?(?:곳|군데|끼)|두\\s?(?:곳|군데))\\s?더|더\\s?(?:넣|추가|먹|가고)|또\\s|추가로");
    private static final Pattern SWAP = Pattern.compile("말고|대신|바꿔|바꾸|바꿀|변경|교체");
    private static final Pattern FILL = Pattern.compile("채워|채우|알차|많이|빡빡하게|빡세게|더\\s?(?:넣|추가)|몇\\s?(?:군데|곳)|여러");
    private static final Pattern LAST = Pattern.compile("(?:마지막|맨\\s?(?:뒤|끝)|끝)\\s?(?:에|으로|쯤|코스|순서)");
    private static final Pattern FIRST = Pattern.compile("(?:맨|제일|가장)\\s?(?:처음|먼저|앞)|(?:처음|시작)(?:에|으로)|첫\\s?(?:코스|순서)(?:로|에)|아침\\s?일찍");
    private static final Pattern RETIME = Pattern.compile("\\d\\s*시|\\d:\\d|\\d\\s*분|시간|시각|늦|일찍|빨리|이르|오래|길게|짧게|순서|먼저|나중|앞당|미뤄|미루|뒤로|앞으로|옮");
    private static final Pattern MOVE = Pattern.compile("옮|이동|바꿔|바꾸|변경|순서|(?:날|일차)(?:로|으로)|먼저|나중");
    private static final Pattern LATER = Pattern.compile("오후|저녁|점심|밤|야간|\\d\\s*시|\\d:\\d");
    /** 인원 이야기. "1명이 못 먹어"는 인원이 아니다 */
    private static final Pattern PEOPLE = Pattern.compile("\\d\\s*(?:명|인)(?!이?\\s*(?:해산물|못|안))|인원|혼자|둘이|셋이|넷이|친구|가족|일행|커플|부부|연인|애인|부모|아이|동행|같이|함께");
    private static final Pattern KEEP_AFTER = Pattern.compile("^\\s*(?:은|는|도|을|를)?\\s*(?:일정\\s*)?(?:은|는|을|를)?\\s*(?:그대로|유지|건드리지|놔두|놔둬|냅둬)");
    private static final Pattern DROP_AFTER = Pattern.compile("^\\s*(?:은|는|을|를)?\\s*(?:일정\\s*)?(?:통째로|전부|다|아예)?\\s*(?:빼|없애|삭제|취소|못\\s?가)");

    private final String text;
    private final String said;
    private final int dayCount;
    private final Set<Integer> days = new TreeSet<>();
    private final Set<Integer> frozen = new HashSet<>();
    private final Set<Integer> dropped = new TreeSet<>();
    private final Set<Integer> relaxed = new TreeSet<>();
    private final boolean ease;

    private record Mention(int start, int end, List<Integer> days) {
    }

    private EditNote(String text, int dayCount, String said) {
        this.text = text;
        this.said = said;
        this.dayCount = dayCount;
        List<Mention> mentions = mentions();
        for (Mention m : mentions) {
            String after = text.substring(m.end());
            if (KEEP_AFTER.matcher(after).find()) {
                frozen.addAll(m.days());
                continue;
            }
            if (DROP_AFTER.matcher(after).find()) {
                dropped.addAll(m.days());
            }
            days.addAll(m.days());
        }
        days.removeAll(frozen);
        Matcher e = EASE.matcher(text);
        boolean found = false;
        while (e.find()) {
            found = true;
            relaxed.addAll(easeTarget(mentions, e.start(), e.end()));
        }
        relaxed.removeAll(frozen);
        ease = found;
    }

    /** dayCount 는 기존 초안의 일차 수 ("마지막 날"을 읽는 데 쓴다) */
    static EditNote of(String note, int dayCount) {
        return of(note, dayCount, note);
    }

    /** said 는 사용자가 이번에 한 말 그대로. AI 가 고쳐 쓴 문장에 없던 "추가로", "마지막에"가 섞이지 않게 순서와 개수는 이 말로 읽는다 */
    static EditNote of(String note, int dayCount, String said) {
        return new EditNote(note == null ? "" : note, dayCount, said == null ? "" : said);
    }

    static boolean isEase(String text) {
        return text != null && EASE.matcher(text).find();
    }

    static boolean mentionsPeople(String text) {
        return text != null && PEOPLE.matcher(text).find();
    }

    private List<Mention> mentions() {
        List<Mention> out = new ArrayList<>();
        Matcher m = DAY.matcher(text);
        while (m.find()) {
            List<Integer> found = new ArrayList<>();
            if (m.group(1) != null) {
                String word = switch (m.group(1)) {
                    case "두" -> "둘";
                    case "세" -> "셋";
                    case "네" -> "넷";
                    default -> m.group(1);
                };
                found.add(ORDER.indexOf(word) + 1);
            } else if (m.group(2) != null) {
                Integer from = null;
                Matcher n = Pattern.compile("(\\d{1,2})|([~-])").matcher(m.group(2));
                boolean range = false;
                while (n.find()) {
                    if (n.group(2) != null) {
                        range = true;
                        continue;
                    }
                    int day = Integer.parseInt(n.group(1));
                    for (int d = range && from != null ? from + 1 : day; d <= day; d++) {
                        found.add(d);
                    }
                    from = day;
                    range = false;
                }
            } else {
                found.add(m.group().startsWith("이튿날") ? 2 : dayCount);
            }
            found.removeIf(d -> d < 1 || d > dayCount);
            if (!found.isEmpty()) {
                out.add(new Mention(m.start(), m.end(), found));
            }
        }
        return out;
    }

    /** 느슨하게 해 달라는 말에 가장 가까운 앞쪽 일차. 없으면 바로 뒤 일차, 그것도 없거나 "전체적으로"면 모든 날 */
    private Set<Integer> easeTarget(List<Mention> mentions, int start, int end) {
        Mention before = null;
        Mention after = null;
        for (Mention m : mentions) {
            if (m.end() <= start) {
                before = m;
            } else if (after == null && m.start() >= end && m.start() - end <= 10) {
                after = m;
            }
        }
        if (before != null && !text.substring(before.end(), start).matches("(?s).*(?:전체|전반|모두|모든).*")) {
            return new TreeSet<>(before.days());
        }
        return before == null && after != null ? new TreeSet<>(after.days()) : allDays();
    }

    private Set<Integer> allDays() {
        Set<Integer> all = new TreeSet<>();
        for (int d = 1; d <= dayCount; d++) {
            all.add(d);
        }
        return all;
    }

    /** 말한 일차 (없으면 빈 집합 = 어느 날이든) */
    Set<Integer> days() {
        return days;
    }

    /** "첫날은 빼 줘"처럼 통째로 빼 달라고 한 일차 (기간이 줄 때만 쓴다) */
    Set<Integer> dropped() {
        return dropped;
    }

    boolean allows(int dayNo) {
        return !frozen.contains(dayNo) && (days.isEmpty() || days.contains(dayNo));
    }

    /** 느슨하게 할 일차. 어느 날인지 말하지 않았으면 AI 가 고른 날을 쓴다 */
    Set<Integer> relaxDays(List<Integer> fromAi) {
        Set<Integer> ai = new TreeSet<>();
        if (fromAi != null) {
            fromAi.stream().filter(d -> d != null && d >= 1 && d <= dayCount && allows(d)).forEach(ai::add);
        }
        if (ease) {
            return days.isEmpty() && !ai.isEmpty() ? ai : relaxed;
        }
        return MAYBE_EASE.matcher(text).find() ? ai : Set.of();
    }

    boolean mayRemove() {
        return ease || REMOVE.matcher(text).find();
    }

    /** 이미 있어도 하나 더 넣어 달라는 말 ("저녁 먹을 데 하나 더") */
    boolean wantsMore() {
        return MORE.matcher(said).find();
    }

    /** 있던 곳을 다른 곳으로 바꿔 달라는 말 ("점심은 막창집으로 바꿔줘") */
    boolean replaces() {
        return SWAP.matcher(said).find();
    }

    /** 부탁한 곳 말고도 더 채워 달라는 말 */
    boolean fills() {
        return FILL.matcher(said).find();
    }

    /** 하루의 마지막 순서에 넣어 달라는 말 ("마지막 날"은 아니다) */
    boolean lastOfDay() {
        return LAST.matcher(said).find();
    }

    /** 하루의 첫 순서에 넣어 달라는 말 */
    boolean firstOfDay() {
        return !lastOfDay() && FIRST.matcher(said).find();
    }

    /** 말한 끼니의 시각. 없으면 null */
    String mealTime() {
        return said.contains("점심") ? "12:00" : said.contains("저녁") ? "18:00" : said.contains("아침") ? "09:00" : null;
    }

    /** "좀 더 널널하게"의 '더'처럼 느슨하게 해 달라는 말은 넣어 달라는 뜻이 아니다 */
    boolean mayAdd() {
        return (ease ? ADD_ONLY : ADD).matcher(text).find();
    }

    /** 오전이 아닌 때를 말했는지 */
    boolean laterInDay() {
        return LATER.matcher(text).find();
    }

    boolean mayRetime() {
        return RETIME.matcher(text).find();
    }

    boolean mayMove() {
        return MOVE.matcher(text).find();
    }

    /** 이 장소를 이름으로 말했는지 (괄호 설명은 빼고, 이름의 3자 이상 낱말 하나라도 문장에 있으면) */
    boolean mentions(String name) {
        if (name == null || name.isBlank() || text.isBlank()) {
            return false;
        }
        String note = DraftWarnings.key(text);
        String plain = name.replaceAll("\\[[^\\]]*\\]|\\([^)]*\\)", " ").trim();
        if (plain.length() >= 2 && note.contains(DraftWarnings.key(plain))) {
            return true;
        }
        for (String word : plain.split("\\s+")) {
            if (word.length() >= 3 && note.contains(DraftWarnings.key(word))) {
                return true;
            }
        }
        return false;
    }
}
