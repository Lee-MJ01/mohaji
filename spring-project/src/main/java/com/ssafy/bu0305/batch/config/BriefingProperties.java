package com.ssafy.bu0305.batch.config;

import java.nio.file.Path;
import java.time.Duration;

import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("enjoytrip.batch.briefing")
public record BriefingProperties(@NotNull Path reportDir, String fontPath, @NotNull Duration aiInterval) {

    public static final String JOB_NAME = "regionalTravelBriefingJob";

    public BriefingProperties {
        if (aiInterval != null && aiInterval.isNegative()) {
            throw new IllegalArgumentException("Briefing AI interval must be nonnegative");
        }
    }
}
