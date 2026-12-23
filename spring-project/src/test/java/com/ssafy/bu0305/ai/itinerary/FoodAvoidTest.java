package com.ssafy.bu0305.ai.itinerary;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class FoodAvoidTest {

    private static final List<String> SEA = List.of("해산물");

    @ParameterizedTest
    @ValueSource(strings = { "강호중마라도물회", "나운터횟집", "강문어화횟집", "금수복국", "할매재첩국", "해물뚝배기", "여수수산", "조개구이 천국", "소문난 게장백반",
            "꽃게나라", "영덕대게", "낙지한마리", "쭈꾸미볶음", "장어명가", "마산아구찜", "통영굴국밥", "서작가초밥집", "전복죽 본점", "포항 회" })
    void 해산물집은_이름으로_거른다(String name) {
        assertThat(FoodAvoid.blocks(SEA, name, 39)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = { "마을회관식당", "육회비빔밥", "대복성", "수복돼지국밥", "오복삼계탕", "복성반점", "교회 앞 분식", "동굴카페", "한옥마을 비빔밥",
            "일품한우", "행복한 밥상", "월정리갈비밥" })
    void 이름이_비슷할_뿐인_곳은_남긴다(String name) {
        assertThat(FoodAvoid.blocks(SEA, name, 39)).isFalse();
    }

    @Test
    void 음식점만_거르고_관광지는_건드리지_않는다() {
        assertThat(FoodAvoid.blocks(SEA, "자갈치 수산시장", 38)).isFalse();
        assertThat(FoodAvoid.blocks(null, "나운터횟집", 39)).isFalse();
    }

    @ParameterizedTest
    @CsvSource({ "고기, 일품한우, true", "고기, 할매재첩국, false", "회, 나운터횟집, true", "회, 할매재첩국, false", "매운 거, 신불닭, false",
            "곱창, 할매곱창, true" })
    void 다른_음식도_낱말로_거른다(String avoid, String name, boolean blocked) {
        assertThat(FoodAvoid.blocks(List.of(avoid), name, 39)).isEqualTo(blocked);
    }

    @Test
    void 문장에서_빼_달라는_음식을_읽는다() {
        assertThat(FoodAvoid.fromNote("해산물은 빼줘 한 명이 못 먹어")).containsExactly("해산물");
        assertThat(FoodAvoid.fromNote("나 회 못 먹어")).containsExactly("회");
        assertThat(FoodAvoid.fromNote("마을회관은 빼줘")).isEmpty();
        assertThat(FoodAvoid.fromNote("해산물 맛집 넣어줘")).isEmpty();
    }
}
