package com.ssafy.bu0305.ai.tool;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.ssafy.bu0305.ai.tool.PlaceWords.Word;

/** 말한 낱말을 유형·같은 뜻 묶음·이름으로 나누는지 */
class PlaceWordsTest {

    private static PlaceWords of(String text, Integer type) {
        return PlaceWords.of(List.of(text.split(" ")), type);
    }

    @ParameterizedTest
    @CsvSource({ "글램핑장, 글램핑", "카페 투어, 카페", "카페투어, 카페", "해돋이 볼 만한 데, 해돋이", "해돋이명소, 해돋이", "조용한 겨울바다, 바다",
            "비 오는 날 실내, 비", "단체 엠티 숙소, 엠티", "사진 잘 나오는 곳, 사진", "강아지 동반, 강아지", "애견카페, 카페 애견" })
    void 군말과_계절을_버리고_찾는_것만_남긴다(String text, String expected) {
        PlaceWords said = of(text, null);

        assertThat(String.join(" ", said.words().stream().map(Word::text).toList())).isEqualTo(expected);
        assertThat(said.onlyKnown()).isTrue();
        assertThat(said.phrase()).isNull();
    }

    @Test
    void 이름은_나누거나_넓히지_않는다() {
        PlaceWords said = of("해운대해수욕장", null);

        assertThat(said.words()).containsExactly(new Word("해운대해수욕장", List.of("해운대해수욕장")));
        assertThat(said.phrase()).isEqualTo("해운대해수욕장");
        assertThat(of("동궁과 월지", null).phrase()).isEqualTo("동궁과월지");
    }

    @Test
    void 찾는_것의_종류가_분명하면_AI가_잘못_고른_유형을_쓰지_않는다() {
        assertThat(of("글램핑", 32).types()).contains(28);
        assertThat(of("카페", 25).types()).containsExactly(39);
        assertThat(of("술집", null).types()).containsExactly(39);
        assertThat(of("실내", 12).types()).containsExactly(14); // AI 는 볼거리면 무엇이든 관광지라고 넘긴다
        // 유형이 뚜렷하면 그대로
        assertThat(of("바다", 32).types()).containsExactly(32);
        assertThat(of("맥주 축제", null).types()).containsExactly(15);
        assertThat(of("커피 박물관", null).types()).containsExactly(14);
    }

    @Test
    void 군말과_유형뿐이면_낱말이_없다() {
        assertThat(of("맛집 추천", null)).isEqualTo(new PlaceWords(List.of(), List.of(39), true, false));
        assertThat(of("가볼만한곳", null)).isEqualTo(new PlaceWords(List.of(), List.of(), false, false));
        assertThat(of("겨울 축제", null).words()).extracting(Word::text).containsExactly("겨울"); // 겨울만 남으면 쓴다
    }
}
