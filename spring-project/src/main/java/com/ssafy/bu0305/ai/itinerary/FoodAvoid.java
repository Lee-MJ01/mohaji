package com.ssafy.bu0305.ai.itinerary;

import java.util.List;
import java.util.regex.Pattern;

import com.ssafy.bu0305.ai.itinerary.CandidatePool.Candidate;

/** 빼 달라는 음식 종류("해산물")를 식당 이름 낱말로 거른다. 자료에 메뉴가 없어 이름에 드러난 것만 알 수 있다 */
final class FoodAvoid {

    private static final int RESTAURANT = 39;
    /** '회관'·'교회'·'육회'·'동굴'·'행복집'처럼 오해할 낱말은 앞뒤 글자로 뺀다 */
    private static final String RAW = "횟|물회|막회|활어|세꼬시|선어|초밥|스시|사시미|sushi"
            + "|(?<![육교대사연협학동친집개국조인녀년원])회(?=$|[\\s\\d(\\[,&]|집|센|타운|덮밥|마을|정식|국수|무침|포차|뜨)";
    private static final String OYSTER = "(?<![동토얼땅너])굴(?=국|밥|구이|찜|전|보쌈|짬뽕|요리|마을|집|튀김|무침|정식|하우스)|생굴|석화";
    private static final String CRAB = "대게|꽃게|홍게|게장|게찜|게국지|크랩|박달게|털게|돌게|참게";
    private static final String SEA = "해산물|해물|해녀|수산|어시장|어촌|생선|매운탕|씨푸드|seafood|조개|바지락|백합|가리비|홍합|꼬막|재첩|소라|고둥"
            + "|전복|멍게|해삼|성게|낙지|쭈꾸미|주꾸미|문어|오징어|한치|새우|대하(?=구이|집|찜)|랍스터|바닷가재|장어|아구|아귀|대구탕|대구뽈|뽈락|뽈찜"
            + "|동태|명태|생태(?=탕|찌개)|코다리|황태|북어|갈치|고등어|삼치|꽁치|가자미|도다리|광어|우럭|조기(?=구이|찜|매운|정식)|굴비|민어|방어|숭어|전어"
            + "|과메기|홍어|병어|멸치|도루묵|물메기|곰치|서대|참치|연어|(?<![행만축전])복(?=국|집|어|지리|매운탕|요리)";
    private static final Pattern RAW_ONLY = pattern(RAW);
    private static final Pattern SEAFOOD = pattern(RAW + "|" + OYSTER + "|" + CRAB + "|" + SEA);
    private static final Pattern MEAT = pattern("고기|갈비|삼겹|한우|곱창|막창|대창|족발|보쌈|스테이크|돼지|육회|정육|닭|치킨|흑돈|돈까스|돈가스|돈카츠|순대"
            + "|곰탕|설렁탕|숯불|바베큐|바비큐|오리|양꼬치|제육|버거|국밥");
    private static final Pattern FLOUR = pattern("국수|면옥|냉면|밀면|라면|라멘|우동|짬뽕|짜장|파스타|스파게티|피자|빵|베이커리|만두|수제비|소바|버거");

    private static final Pattern IN_NOTE = Pattern.compile("(?<![가-힣])(해산물|해물|수산물|생선회|생선|날것|날\\s?음식|회|굴|조개|새우|고기|육류|밀가루)\\s*"
            + "(?:음식|요리|종류|류|집|식당)?\\s*(?:은|는|을|를|도|만)?\\s*(?:다|전부|모두|좀|아예)?\\s*(?:빼|제외|못\\s?먹|안\\s?먹|싫|피해|피하|알레르기|알러지)");

    private FoodAvoid() {
    }

    private static Pattern pattern(String words) {
        return Pattern.compile(words, Pattern.CASE_INSENSITIVE);
    }

    /** 고칠 내용 문장에서 빼 달라고 한 음식 종류 ("해산물은 빼 줘", "회 못 먹어") */
    static List<String> fromNote(String note) {
        List<String> out = new java.util.ArrayList<>();
        java.util.regex.Matcher m = IN_NOTE.matcher(note == null ? "" : note);
        while (m.find()) {
            out.add(m.group(1));
        }
        return out;
    }

    static boolean blocks(List<String> avoid, Candidate c) {
        return c != null && blocks(avoid, c.name(), c.contentTypeId());
    }

    /** 음식점만 본다 (관광지·숙소 이름은 음식 종류로 거르지 않는다) */
    static boolean blocks(List<String> avoid, String name, int contentTypeId) {
        return avoid != null && name != null && contentTypeId == RESTAURANT
                && avoid.stream().anyMatch(word -> blocks(word, name));
    }

    private static boolean blocks(String word, String name) {
        String key = DraftWarnings.key(word).replaceAll("(?:음식|요리|종류|류|메뉴|식당|집)$", "");
        if (key.isEmpty()) {
            return false;
        }
        if (key.matches(".*(?:해산물|해물|수산|생선|어패|갑각).*")) {
            return SEAFOOD.matcher(name).find();
        }
        return switch (key) {
            case "회", "날것", "생회", "날음식" -> RAW_ONLY.matcher(name).find();
            case "굴" -> Pattern.compile(OYSTER).matcher(name).find();
            case "게" -> Pattern.compile(CRAB).matcher(name).find();
            case "고기", "육류", "육식", "육" -> MEAT.matcher(name).find();
            case "밀가루", "면", "분식" -> FLOUR.matcher(name).find();
            default -> DraftWarnings.key(name).contains(key);
        };
    }
}
