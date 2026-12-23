package com.ssafy.bu0305.ai.itinerary;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class EditNoteTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = { "둘째날 너무 빡센데 좀 널널하게|2", "첫날이 너무 타이트해|1", "마지막 날은 여유롭게 해줘|3", "3일차 쉬엄쉬엄|3",
            "첫날은 그대로 두고 둘째 날만 느슨하게|2", "이튿날 일정 좀 줄여줘|2" })
    void 느슨하게_할_날을_읽는다(String text, int day) {
        assertThat(EditNote.of(text, 3).relaxDays(List.of())).containsExactly(day);
    }

    @Test
    void 날을_말하지_않으면_모든_날이고_AI가_고른_날이_있으면_그날이다() {
        assertThat(EditNote.of("좀 널널하게 해줘", 2).relaxDays(List.of())).containsExactly(1, 2);
        assertThat(EditNote.of("좀 널널하게 해줘", 2).relaxDays(List.of(2))).containsExactly(2);
        assertThat(EditNote.of("1, 2일차 널널하게", 3).relaxDays(List.of())).containsExactly(1, 2);
    }

    @ParameterizedTest
    @ValueSource(strings = { "너무 널널한데 더 채워줘", "빡세게 짜줘", "2일로 줄여줘", "첫날 저녁에 먹을 데도 넣어줘", "애월 카페 넣어줘",
            "해운대는 사람이 너무 많아 다른 데로 바꿔줘" })
    void 느슨하게_해_달라는_말이_아니다(String text) {
        assertThat(EditNote.of(text, 3).relaxDays(List.of())).isEmpty();
    }

    @Test
    void 말한_날만_고칠_수_있고_그대로_두라는_날은_못_건드린다() {
        EditNote first = EditNote.of("첫날 저녁에 먹을 데도 넣어줘", 3);
        assertThat(first.allows(1)).isTrue();
        assertThat(first.allows(2)).isFalse();
        assertThat(first.mayRemove()).isFalse();
        EditNote kept = EditNote.of("첫날은 그대로 두고 카페 추가해줘", 3);
        assertThat(kept.allows(1)).isFalse();
        assertThat(kept.allows(2)).isTrue();
    }

    @Test
    void 더_널널하게는_더_넣으라는_말이_아니다() {
        assertThat(EditNote.of("둘째날 좀 더 널널하게", 2).mayAdd()).isFalse();
        assertThat(EditNote.of("둘째날 널널하게 하고 카페 하나 넣어줘", 2).mayAdd()).isTrue();
        assertThat(EditNote.of("일정이 너무 많아", 2).relaxDays(List.of())).containsExactly(1, 2);
    }

    @Test
    void 이름을_말한_장소를_알아본다() {
        EditNote note = EditNote.of("황리단길은 빼줘", 2);
        assertThat(note.mentions("경주 황리단길")).isTrue();
        assertThat(note.mentions("동궁과 월지")).isFalse();
    }

    @Test
    void 못_먹는_사람_수는_인원_이야기가_아니다() {
        assertThat(EditNote.mentionsPeople("1명이 못 먹어")).isFalse();
        assertThat(EditNote.mentionsPeople("4명으로 바꿔줘")).isTrue();
    }

    @ParameterizedTest
    @CsvSource({ "거기에 애월 카페 하나 넣어줘, 애월 카페", "첫날 저녁에 먹을 데도 넣어줘, 첫날 저녁에 먹을 데", "야경 볼 곳 추가해줘, 야경" })
    void 문장에서_종류로_부탁한_곳을_읽는다(String text, String want) {
        assertThat(WantFinder.fromNote(text)).isEqualTo(want);
    }

    @Test
    void 종류_말을_떼면_지역만_남는다() {
        assertThat(WantFinder.terms("애월 카페")).containsExactly("애월");
        assertThat(WantFinder.terms("애월카페")).containsExactly("애월");
        assertThat(WantFinder.terms("첫날 저녁에 먹을 데")).isEmpty();
        assertThat(WantFinder.terms("협재 쪽 맛집 하나")).containsExactly("협재");
        assertThat(WantFinder.fromNote("카페는 빼줘")).isNull();
    }

    @Test
    void 순서와_개수는_AI가_고쳐_쓴_문장이_아니라_사용자가_한_말로_읽는다() {
        EditNote note = EditNote.of("첫날 저녁 식당을 추가로 넣기", 2, "첫날 저녁에 먹을 데도 넣어줘");
        assertThat(note.wantsMore()).isFalse();
        assertThat(note.mealTime()).isEqualTo("18:00");
        assertThat(EditNote.of("", 2, "저녁 먹을 데 하나 더 넣어줘").wantsMore()).isTrue();
        assertThat(EditNote.of("", 2, "첫날 마지막에 카페").lastOfDay()).isTrue();
        assertThat(EditNote.of("", 2, "마지막 날에 카페").lastOfDay()).isFalse();
        assertThat(EditNote.of("", 2, "둘째날 맨 처음에 카페").firstOfDay()).isTrue();
        assertThat(EditNote.of("", 2, "첫날에 카페").firstOfDay()).isFalse();
        assertThat(EditNote.of("", 2, "점심은 막창집으로 바꿔줘").replaces()).isTrue();
    }
}
