package com.ssafy.bu0305.batch.domain;

import java.time.LocalDate;

public record BriefingListing(Long briefingId, LocalDate reportDate, long executionId, String status,
                              int articleCount, int aiCount, int fallbackCount, int failedFeeds,
                              String pdfName, String pdfSha256) { }
