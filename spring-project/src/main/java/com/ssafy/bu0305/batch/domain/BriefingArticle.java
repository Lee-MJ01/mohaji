package com.ssafy.bu0305.batch.domain;

import java.time.LocalDateTime;

public record BriefingArticle(long briefingId, int regionCode, String regionName, String linkHash,
                              String link, String rawTitle, String source, String excerpt,
                              LocalDateTime publishedAt, String cleanTitle, Integer rankNo) {

    public BriefingArticle ranked(String title, int rank) {
        return new BriefingArticle(briefingId, regionCode, regionName, linkHash, link, rawTitle, source,
                excerpt, publishedAt, title, rank);
    }
}
