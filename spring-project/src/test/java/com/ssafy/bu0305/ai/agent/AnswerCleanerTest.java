package com.ssafy.bu0305.ai.agent;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AnswerCleanerTest {
    private static final String ID = "12345678-ABCD-1234-abcd-123456789abc";
    private static final String TAG = "[초안 " + ID + "]";

    @Test
    void removesTagsAndLabelsAroundTheAnswer() {
        assertThat(AnswerCleaner.clean(TAG + " 부산 " + TAG + "일정이에요. 초안 번호：" + ID + " " + TAG))
                .isEqualTo("부산 일정이에요.");
        assertThat(AnswerCleaner.clean("초안 Id: " + ID)).isEmpty();
    }

    @Test
    void trimsLinesAndKeepsAtMostTwoBlankLines() {
        assertThat(AnswerCleaner.clean("  첫째 날 \r\n " + TAG + " \r\n \r\n \r\n  둘째 날  "))
                .isEqualTo("첫째 날\n\n\n둘째 날");
    }

    @Test
    void removesMarkdownBoldAndHeadingMarks() {
        assertThat(AnswerCleaner.clean("## 추천\n- **강원 삼척** — 온천, __부산__ 바다\n2 * 3 = 6"))
                .isEqualTo("추천\n- 강원 삼척 — 온천, 부산 바다\n2 * 3 = 6");
    }

    @Test
    void handlesNullAndLeavesPlainAnswerAlone() {
        assertThat(AnswerCleaner.clean(null)).isEmpty();
        assertThat(AnswerCleaner.clean("즐거운 여행 되세요!")).isEqualTo("즐거운 여행 되세요!");
    }

    @Test
    void 겹친_끝말은_하나로_줄이고_요요라는_낱말은_둔다() {
        assertThat(AnswerCleaner.clean("점심을 바꿨어요요 🚗\n알려 주세요요.")).isEqualTo("점심을 바꿨어요 🚗\n알려 주세요.");
        assertThat(AnswerCleaner.clean("요요 박물관에 가요")).isEqualTo("요요 박물관에 가요");
    }
}
