package com.ssafy.bu0305.batch.domain;

public record BriefingRegion(long briefingId, int regionCode, String regionName, int articleCount,
                             Mode summaryMode, String reasonCode, String summaryText) {
    public enum Mode { PENDING, AI, FALLBACK }
}
