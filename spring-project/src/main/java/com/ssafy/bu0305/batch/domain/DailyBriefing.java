package com.ssafy.bu0305.batch.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record DailyBriefing(long briefingId, LocalDate reportDate, long jobInstanceId, LocalDateTime cutoffAt,
                           LocalDateTime collectedAt, int feedCount, int failedFeeds, int fetchedCount,
                           int articleCount, String pdfName, String pdfSha256, LocalDateTime renderedAt) { }
