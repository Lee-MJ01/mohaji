package com.ssafy.bu0305.taste;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.exception.ApiException;

/** 밸런스 게임 점수·유형 이름 (DB 없이) */
class TasteScorerTest {

    /** 축마다 오른쪽(+)을 고르는 답 */
    private static String allRight() {
        StringBuilder sb = new StringBuilder();
        for (TasteQuestions.Question q : TasteQuestions.ALL) {
            sb.append(q.aRight() ? 'A' : 'B');
        }
        return sb.toString();
    }

    private static String flip(String a) {
        return a.replace('A', 'x').replace('B', 'A').replace('x', 'B');
    }

    @Test
    void 질문은_축마다_두_개씩_번호는_차례대로() {
        assertEquals(12, TasteQuestions.ALL.size());
        for (int i = 0; i < TasteQuestions.ALL.size(); i++) {
            assertEquals(i + 1, TasteQuestions.ALL.get(i).no());
        }
        TasteQuestions.PER_AXIS.values().forEach(n -> assertEquals(2, n));
    }

    @Test
    void 모두_오른쪽이면_100_모두_왼쪽이면_마이너스_100() {
        TasteScorer.score(allRight()).values().forEach(v -> assertEquals(100, v));
        TasteScorer.score(flip(allRight())).values().forEach(v -> assertEquals(-100, v));
    }

    @Test
    void 반대로_고르거나_상관없음이면_0_한쪽만이면_50() {
        // 1번(PACE, A=빡빡)만 A, 7번(PACE, A=여유)은 A → 서로 상쇄
        StringBuilder sb = new StringBuilder(allRight());
        sb.setCharAt(6, 'A');
        assertEquals(0, TasteScorer.score(sb.toString()).get(TasteAxis.PACE));
        sb.setCharAt(6, '-');
        assertEquals(50, TasteScorer.score(sb.toString()).get(TasteAxis.PACE));
    }

    @Test
    void 답_검사() {
        assertThrows(ApiException.class, () -> TasteScorer.clean("AB"));
        assertThrows(ApiException.class, () -> TasteScorer.clean("ABCABCABCABC"));
        assertThrows(ApiException.class, () -> TasteScorer.clean("AAAAA-------")); // 5개만 고름
        assertEquals("AAAAAA------", TasteScorer.clean(" aaaaaa------ "));
    }

    @Test
    void 유형_이름은_가장_센_축_형용사와_두번째_축_이름() {
        Map<TasteAxis, Integer> s = new EnumMap<>(TasteAxis.class);
        for (TasteAxis a : TasteAxis.values()) {
            s.put(a, 0);
        }
        assertEquals("무엇이든 좋은 여행자", TasteScorer.typeName(s));
        s.put(TasteAxis.PACE, -100);
        assertEquals("느긋한 여행자", TasteScorer.typeName(s));
        s.put(TasteAxis.NATURE, 50);
        assertEquals("느긋한 자연파", TasteScorer.typeName(s));
        s.put(TasteAxis.FOOD, 100); // 같은 세기면 축 순서 (PACE 먼저)
        assertEquals("느긋한 먹방파", TasteScorer.typeName(s));
        assertEquals(List.of("#여유", "#먹방", "#자연"), TasteScorer.tags(s));
    }
}
