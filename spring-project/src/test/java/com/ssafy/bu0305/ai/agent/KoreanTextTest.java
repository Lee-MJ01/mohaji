package com.ssafy.bu0305.ai.agent;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class KoreanTextTest {

    @ParameterizedTest
    @ValueSource(strings = { "二日目の宿泊先として 강북구의 리치다이아몬드호텔을 제안해요.", "推荐景点 근처예요", "Great place to visit", "Хорошее 장소예요" })
    void 다른_언어가_섞인_이유는_기본_문장으로_바꾼다(String text) {
        assertThat(KoreanText.orElse(text, "기본")).isEqualTo("기본");
    }

    @ParameterizedTest
    @ValueSource(strings = { "불국사(佛國寺)의 석탑을 둘러봐요.", "SEA LIFE 부산아쿠아리움에서 쉬어 가요.", "국립중앙박물관 新관을 봐요." })
    void 한국어_문장은_그대로_둔다(String text) {
        assertThat(KoreanText.orElse(text, "기본")).isEqualTo(text);
    }

    @Test
    void 답변에서는_다른_언어가_섞인_문장만_뺀다() {
        assertThat(KoreanText.dropForeignSentences("첫째 날을 줄였어요 😊\n둘째 날은 그대로예요. Дates are still 미정이라 날씨는 반영하지 않았어요."))
                .isEqualTo("첫째 날을 줄였어요 😊\n둘째 날은 그대로예요. ");
        assertThat(KoreanText.dropForeignSentences("약 70.2km예요. KTX로 가요.")).isEqualTo("약 70.2km예요. KTX로 가요.");
        assertThat(KoreanText.dropForeignSentences("すみません")).isEqualTo("すみません");
    }

    @Test
    void 빈_값은_그대로_돌려준다() {
        assertThat(KoreanText.orElse(null, "기본")).isNull();
        assertThat(KoreanText.orElse(" ", "기본")).isEqualTo(" ");
    }
}
