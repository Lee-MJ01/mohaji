package com.ssafy.bu0305.taste;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 밸런스 게임 질문 (축마다 2개, 12개). 순서가 곧 저장 위치(answers 의 몇 번째 글자)라
 * 바꾸거나 끼워 넣으려면 SET 을 올리고 예전 답은 다시 하게 한다.
 * aRight = true 면 A 가 축의 오른쪽(+), false 면 B 가 오른쪽.
 */
public final class TasteQuestions {

    public static final int SET = 1;

    public record Question(int no, TasteAxis axis, String emojiA, String a, String emojiB, String b, boolean aRight) {
    }

    public static final List<Question> ALL = List.of(
            new Question(1, TasteAxis.PACE, "🌅", "일출 보고 하루 10곳", "😴", "늦잠 자고 카페 두 곳", true),
            new Question(2, TasteAxis.ACTIVE, "🪂", "패러글라이딩·서핑", "♨️", "온천에서 푹 쉬기", true),
            new Question(3, TasteAxis.NATURE, "🌲", "숲속 오두막에서 1박", "🏙️", "도심 루프탑 호텔에서 1박", true),
            new Question(4, TasteAxis.FOOD, "🍜", "줄 서는 맛집 세 곳", "🏞️", "전망 좋은 명소 세 곳", true),
            new Question(5, TasteAxis.CULTURE, "🏯", "고궁·박물관 해설 투어", "🛍️", "요즘 뜨는 팝업 스토어", true),
            new Question(6, TasteAxis.BUDGET, "🛏️", "숙소는 잠만 자면 OK", "🏨", "숙소도 여행, 좋은 곳으로", false),
            new Question(7, TasteAxis.PACE, "🧭", "발길 닿는 대로", "📋", "분 단위 계획표", false),
            new Question(8, TasteAxis.ACTIVE, "🛺", "택시 타고 편하게", "👟", "걸어서 3만 보", false),
            new Question(9, TasteAxis.NATURE, "🌃", "야경 명소 투어", "🌊", "바다 보며 멍때리기", false),
            new Question(10, TasteAxis.FOOD, "📸", "먹는 건 간단히, 볼거리에", "🍱", "경비 절반은 먹는 데", false),
            new Question(11, TasteAxis.CULTURE, "☕", "힙한 골목 카페 거리", "🏘️", "전통 한옥 마을", false),
            new Question(12, TasteAxis.BUDGET, "💎", "돈 들어도 특별한 체험", "🆓", "무료 명소 위주로", true));

    /** 한 축에 몇 문제인지 (점수 크기 맞추기) */
    static final Map<TasteAxis, Integer> PER_AXIS;

    static {
        Map<TasteAxis, Integer> m = new EnumMap<>(TasteAxis.class);
        ALL.forEach(q -> m.merge(q.axis(), 1, Integer::sum));
        PER_AXIS = m;
    }

    private TasteQuestions() {
    }
}
