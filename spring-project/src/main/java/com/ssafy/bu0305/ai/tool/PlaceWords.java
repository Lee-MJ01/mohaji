package com.ssafy.bu0305.ai.tool;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

/**
 * 말한 낱말을 장소 검색 조건으로 바꾼다 : 군말은 버리고, 유형 낱말("맛집")은 유형으로, 나머지는 같은 뜻끼리 묶는다.
 * asked 는 사용자가 유형을 말했는지, kind 는 첫 낱말이 찾는 것의 종류(카페, 글램핑)인지
 */
record PlaceWords(List<Word> words, List<Integer> types, boolean asked, boolean kind) {

    /** terms 가 하나면 묶음에 없는 말(장소·동네 이름)이다 */
    record Word(String text, List<String> terms) {
        boolean isName() {
            return terms.size() == 1;
        }
    }

    /** 같은 뜻 낱말 묶음. kind 면 무엇을 찾는지(종류)라서 유형도 이것으로 정하고, 아니면 분위기라 types 를 앞에 두기만 한다 */
    private record Group(List<String> says, List<String> terms, List<Integer> types, boolean kind) {
    }

    private static final int TOUR = 12;
    private static final int CULTURE = 14;
    private static final int FESTIVAL = 15;
    private static final int LEPORTS = 28;
    private static final int STAY = 32;
    private static final int FOOD = 39;

    private static final List<Group> GROUPS = List.of(
            new Group(List.of("카페", "커피", "커피숍", "디저트"), List.of("카페", "커피", "로스터", "디저트"), List.of(FOOD), true),
            new Group(List.of("술집", "술", "포차", "포장마차", "주점", "호프", "이자카야", "펍", "맥주", "와인바"),
                    List.of("술집", "포차", "포장마차", "주점", "호프", "이자카야", "펍", "맥주", "비어", "브루어리", "와인", "막걸리", "루프탑"),
                    List.of(FOOD), true),
            new Group(List.of("글램핑", "카라반"), List.of("글램핑", "카라반"), List.of(LEPORTS, STAY), true),
            new Group(List.of("캠핑", "야영", "오토캠핑", "차박"), List.of("캠핑", "야영", "글램핑", "카라반"), List.of(LEPORTS, STAY), true),
            new Group(List.of("서핑"), List.of("서핑", "서프"), List.of(LEPORTS), true),
            new Group(List.of("엠티", "MT", "워크숍", "워크샵"), List.of("펜션", "리조트", "수련원", "유스호스텔", "연수원"),
                    List.of(STAY), true),
            new Group(List.of("해돋이", "일출", "해맞이"), List.of("해돋이", "일출", "해맞이"), List.of(TOUR), false),
            new Group(List.of("노을", "일몰", "석양", "낙조", "해넘이"), List.of("노을", "일몰", "석양", "낙조", "해넘이"), List.of(TOUR), false),
            new Group(List.of("야경", "야간", "밤", "밤바다"), List.of("야경", "야간", "전망대"), List.of(TOUR), false),
            new Group(List.of("바다", "바닷가", "해변", "해수욕장", "해안"), List.of("해수욕장", "해변", "바다", "해안"), List.of(TOUR), false),
            new Group(List.of("오션뷰", "바다뷰", "바다전망"), List.of("오션", "바다", "해변", "비치", "씨뷰"), List.of(), false),
            new Group(List.of("실내", "비", "비오는날", "비오는", "우천", "장마"),
                    List.of("박물관", "미술관", "전시관", "아쿠아리움", "과학관", "갤러리", "체험관"), List.of(CULTURE), false),
            new Group(List.of("전시", "전시회"), List.of("미술관", "전시", "갤러리"), List.of(CULTURE), false),
            new Group(List.of("놀거리", "즐길거리", "체험거리", "놀이공원", "테마파크", "액티비티"),
                    List.of("체험", "테마파크", "어드벤처", "월드", "레포츠", "서핑", "요트", "루지", "케이블카", "레일바이크", "짚라인",
                            "집라인", "아쿠아리움", "워터파크"),
                    List.of(LEPORTS), false),
            new Group(List.of("사진", "포토존", "인생샷", "인생사진", "인스타"),
                    List.of("전망대", "포토", "스카이워크", "벽화", "해안도로", "수목원"), List.of(TOUR), false),
            new Group(List.of("강아지", "반려견", "반려동물", "반려", "애견", "펫", "댕댕이"),
                    List.of("반려", "애견", "강아지", "펫", "댕댕"), List.of(), false));

    /** 유형을 뜻하는 낱말 : 이름에서 찾지 않고 유형 조건으로 쓴다 */
    private static final Map<String, Integer> TYPE_WORDS = Map.of("맛집", FOOD, "식당", FOOD, "음식점", FOOD, "숙소", STAY,
            "숙박", STAY, "숙박시설", STAY, "축제", FESTIVAL, "행사", FESTIVAL);
    /** 찾는 데 도움이 안 되는 낱말 */
    private static final Set<String> FILLER = Set.of("추천", "여행", "여행지", "관광", "관광지", "명소", "명물", "대표", "장소", "곳", "데",
            "근처", "주변", "쪽", "갈", "가볼", "볼", "놀", "할", "수", "잘", "만한", "갈만한", "가볼만한", "볼만한", "놀만한", "좋은", "괜찮은",
            "보이는", "있는", "나오는", "찍기", "오는", "날", "인기", "유명한", "핫한", "핫플", "요즘", "투어", "탐방", "나들이", "코스",
            "조용한", "한적한", "분위기", "감성", "예쁜", "이쁜", "멋진", "저렴한", "동반", "단체", "친구", "가족", "아이", "혼자", "커플", "데이트",
            "연인", "볼거리", "스팟", "배울", "배우기", "먹을", "마실", "쉴", "머물");
    /** 바다·축제처럼 찾는 것과 함께 말하면 버리는 계절 말 ("겨울 바다") */
    private static final Set<String> SEASON = Set.of("봄", "여름", "가을", "겨울", "새해", "연말", "크리스마스");
    /** 붙여 쓴 말의 꼬리 (글램핑장, 커피집) */
    private static final Set<String> TAIL = Set.of("장", "집", "곳", "데");
    /** 붙여 쓴 말("겨울바다", "카페투어")을 나눌 때 쓰는 낱말, 긴 것부터 */
    private static final List<String> PIECES = Stream.of(GROUPS.stream().flatMap(g -> g.says().stream()), TYPE_WORDS.keySet().stream(),
            FILLER.stream(), SEASON.stream()).flatMap(s -> s).filter(s -> s.length() >= 2).distinct()
            .sorted(Comparator.comparingInt(String::length).reversed()).toList();

    /** 이름 묶음이 너무 많으면 앞의 것만 쓴다 */
    private static final int MAX_WORDS = 4;

    /** askedType 은 AI 가 넘긴 유형 코드 (없으면 null) */
    static PlaceWords of(List<String> spoken, Integer askedType) {
        List<String> tokens = spoken.stream().flatMap(w -> pieces(w).stream()).toList();
        Integer type = askedType;
        List<Word> words = new ArrayList<>();
        List<Group> groups = new ArrayList<>();
        for (String w : tokens) {
            Integer said = TYPE_WORDS.get(w);
            if (said != null) {
                type = askedType == null || said == FESTIVAL ? said : askedType;
            } else if (!FILLER.contains(w) && !SEASON.contains(w)) {
                Group g = groupOf(w);
                if (g == null) {
                    words.add(new Word(w, List.of(w)));
                } else if (!groups.contains(g)) {
                    groups.add(g);
                    words.add(new Word(w, g.terms()));
                }
            }
        }
        if (words.isEmpty()) {
            tokens.stream().filter(SEASON::contains).forEach(w -> words.add(new Word(w, List.of(w))));
        }
        if (words.size() > MAX_WORDS) {
            words.subList(MAX_WORDS, words.size()).clear();
        }

        Group kind = groups.stream().filter(Group::kind).findFirst().orElse(null);
        Integer hinted = words.stream().filter(Word::isName).map(w -> AiToolSupport.matchContentType(w.text()))
                .filter(Objects::nonNull).findFirst().orElse(null);
        // 커피 박물관·맥주 축제처럼 유형이 뚜렷하면 그 유형으로, 아니면 AI 가 고른 유형보다 낱말의 종류를 믿는다
        if (kind != null && type == null && hinted != null && hinted == CULTURE) {
            type = hinted;
        }
        if (kind != null && (type == null || type != CULTURE && type != FESTIVAL)) {
            words.sort(Comparator.comparing(w -> !w.terms().equals(kind.terms())));
            return new PlaceWords(List.copyOf(words), kind.types(), true, true);
        }
        List<Integer> likely = groups.stream().map(Group::types).flatMap(Collection::stream).distinct().toList();
        // AI 는 볼거리면 무엇이든 관광지라고 넘기므로, 분위기 낱말(실내, 놀거리)이 있으면 그 유형을 쓴다
        if (type != null && (type != TOUR || likely.isEmpty())) {
            return new PlaceWords(List.copyOf(words), List.of(type), true, false);
        }
        if (likely.isEmpty() && hinted != null) {
            likely = List.of(hinted);
        }
        return new PlaceWords(List.copyOf(words), likely, false, false);
    }

    /** 장소 이름 없이 분위기·종류만 말했는지 */
    boolean onlyKnown() {
        return !words.isEmpty() && words.stream().noneMatch(Word::isName);
    }

    /** 말한 이름을 띄어쓰기 없이 이은 것. 이름을 말하지 않았으면 null */
    String phrase() {
        String joined = String.join("", words.stream().filter(Word::isName).map(Word::text).toList());
        return joined.isEmpty() ? null : joined;
    }

    private static Group groupOf(String word) {
        return GROUPS.stream().filter(g -> g.says().stream().anyMatch(word::equalsIgnoreCase)).findFirst().orElse(null);
    }

    /** 아는 낱말로 남김없이 나눠지는 말만 나눈다 ("해운대해수욕장"은 그대로 둔다) */
    private static List<String> pieces(String word) {
        List<String> found = split(word);
        return found == null || found.isEmpty() ? List.of(word) : found;
    }

    private static List<String> split(String word) {
        if (word.isEmpty()) {
            return List.of();
        }
        for (String p : PIECES) {
            if (word.startsWith(p)) {
                String left = word.substring(p.length());
                List<String> rest = TAIL.contains(left) ? List.of() : split(left);
                if (rest != null) {
                    return Stream.concat(Stream.of(p), rest.stream()).toList();
                }
            }
        }
        return null;
    }
}
