package com.ssafy.bu0305.taste;

/**
 * 취향 축 6개. 점수 -100 ~ 100 : 음수면 left, 양수면 right 쪽.
 * adj·noun 은 유형 이름("느긋한 자연파")을 만들 때 쓴다 : 가장 센 축의 형용사 + 두 번째 축의 이름.
 */
public enum TasteAxis {
    PACE("여유", "빡빡", new Side("느긋한", "여유파"), new Side("부지런한", "일정 꽉꽉파")),
    ACTIVE("힐링", "액티브", new Side("편안한", "힐링파"), new Side("활동적인", "액티비티파")),
    NATURE("도시", "자연", new Side("도시를 즐기는", "도시파"), new Side("자연을 찾는", "자연파")),
    FOOD("구경", "먹방", new Side("보는 게 남는", "구경파"), new Side("먹는 게 남는", "먹방파")),
    CULTURE("트렌드", "역사·문화", new Side("유행에 밝은", "트렌드 헌터"), new Side("이야기를 찾는", "역사 탐방가")),
    BUDGET("가성비", "플렉스", new Side("알뜰한", "가성비파"), new Side("아낌없는", "플렉스파"));

    public record Side(String adj, String noun) {
    }

    private final String left;
    private final String right;
    private final Side leftSide;
    private final Side rightSide;

    TasteAxis(String left, String right, Side leftSide, Side rightSide) {
        this.left = left;
        this.right = right;
        this.leftSide = leftSide;
        this.rightSide = rightSide;
    }

    public String left() {
        return left;
    }

    public String right() {
        return right;
    }

    /** 점수 부호에 맞는 쪽 (0 이면 null) */
    public Side side(int score) {
        return score > 0 ? rightSide : score < 0 ? leftSide : null;
    }

    /** 화면·JSON 에 쓰는 이름 (pace, active …) */
    public String key() {
        return name().toLowerCase();
    }
}
