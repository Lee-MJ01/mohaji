package com.ssafy.bu0305.batch.domain;

import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

import org.jsoup.Jsoup;

import com.ssafy.bu0305.ai.itinerary.NewsTitleCleaner;

public final class BriefingSelection {

    public static final int MAX_PER_REGION = 8;
    private static final Comparator<BriefingArticle> ORDER = Comparator
            .comparing(BriefingArticle::publishedAt).reversed().thenComparing(BriefingArticle::linkHash);

    private BriefingSelection() { }

    public static List<BriefingArticle> select(List<BriefingArticle> candidates, LocalDateTime cutoff) {
        LocalDateTime earliest = cutoff.minusHours(24);
        var byRegion = new TreeMap<Integer, List<BriefingArticle>>();
        var inWindow = candidates.stream().filter(article -> article.publishedAt() != null
                        && !article.publishedAt().isBefore(earliest) && article.publishedAt().isBefore(cutoff))
                .toList();
        Set<String> regionalLinks = inWindow.stream().filter(article -> article.regionCode() > 0)
                .filter(article -> !cleanTitle(article).isBlank())
                .map(BriefingArticle::linkHash).collect(Collectors.toSet());
        inWindow.stream()
                .filter(article -> article.regionCode() != 0 || !regionalLinks.contains(article.linkHash()))
                .forEach(article -> byRegion.computeIfAbsent(article.regionCode(), key -> new ArrayList<>()).add(article));

        List<BriefingArticle> selected = new ArrayList<>();
        for (var articles : byRegion.values()) {
            articles.sort(ORDER);
            Set<String> seenTitles = new HashSet<>();
            int rank = 0;
            for (var article : articles) {
                String title = cleanTitle(article);
                if (!title.isBlank() && seenTitles.add(title.toLowerCase(Locale.ROOT))) {
                    selected.add(article.ranked(title, ++rank));
                    if (rank == MAX_PER_REGION) {
                        break;
                    }
                }
            }
        }
        return List.copyOf(selected);
    }

    private static String cleanTitle(BriefingArticle article) {
        String plain = Jsoup.parse(article.rawTitle()).text();
        return NewsTitleCleaner.normalize(Normalizer.normalize(plain, Normalizer.Form.NFC));
    }
}
