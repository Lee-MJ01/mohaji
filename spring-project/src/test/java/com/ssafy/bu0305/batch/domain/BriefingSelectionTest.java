package com.ssafy.bu0305.batch.domain;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BriefingSelectionTest {

    private final LocalDateTime cutoff = LocalDateTime.parse("2026-12-10T06:00:00");

    @Test
    void selectsWithinTheHalfOpenWindowAndDropsEmptyTitles() {
        var selected = BriefingSelection.select(List.of(
                article(1, "a", "지난 기사", cutoff.minusHours(24).minusSeconds(1)),
                article(1, "b", "경계 기사", cutoff.minusHours(24)),
                article(1, "c", "미래 기사", cutoff),
                article(1, "d", "날짜 없음", null),
                article(1, "e", "[속보]", cutoff.minusMinutes(1))), cutoff);
        assertThat(selected).extracting(BriefingArticle::linkHash).containsExactly("b");
    }

    @Test
    void deduplicatesNormalizedTitlesAndPrefersRegionalObservations() {
        var time = cutoff.minusHours(1);
        var selected = BriefingSelection.select(List.of(
                article(0, "a", "전국", time),
                article(1, "b", "[속보] " + java.text.Normalizer.normalize("한글 행사", java.text.Normalizer.Form.NFD), time),
                article(1, "a", "한글 행사 - 언론사", time),
                article(2, "a", "한글 행사", time)), cutoff);
        assertThat(selected).extracting(BriefingArticle::regionCode).containsExactly(1, 2);
        assertThat(selected).extracting(BriefingArticle::linkHash).containsExactly("a", "a");
        assertThat(selected).extracting(BriefingArticle::cleanTitle).containsOnly("한글 행사");
    }

    @Test
    void ineligibleRegionalCopiesDoNotHideEligibleNationalNews() {
        var time = cutoff.minusHours(1);
        var selected = BriefingSelection.select(List.of(
                article(0, "a", "전국 기사 하나", time), article(1, "a", "날짜 없음", null),
                article(0, "b", "전국 기사 둘", time), article(1, "b", "오래된 기사", cutoff.minusDays(2)),
                article(0, "c", "전국 기사 셋", time), article(1, "c", "[속보]", time)), cutoff);
        assertThat(selected).extracting(BriefingArticle::linkHash).containsExactly("a", "b", "c");
        assertThat(selected).extracting(BriefingArticle::regionCode).containsOnly(0);
    }

    @Test
    void keepsFullTitlesAndCapsEachRegionAtEight() {
        String prefix = "가".repeat(40);
        var candidates = IntStream.range(0, 9).mapToObj(i ->
                article(1, "link" + i, prefix + i, cutoff.minusMinutes(i + 1))).toList();
        var selected = BriefingSelection.select(candidates, cutoff);
        assertThat(selected).extracting(BriefingArticle::rankNo).containsExactly(1, 2, 3, 4, 5, 6, 7, 8);
        assertThat(selected.getFirst().cleanTitle()).isEqualTo(prefix + 0);
    }

    private BriefingArticle article(int code, String hash, String title, LocalDateTime time) {
        return new BriefingArticle(1L, code, "지역", hash, "https://example.org/" + hash,
                title, null, null, time, null, null);
    }
}
