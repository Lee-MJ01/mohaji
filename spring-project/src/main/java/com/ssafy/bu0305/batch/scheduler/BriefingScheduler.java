package com.ssafy.bu0305.batch.scheduler;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.exception.ApiException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "enjoytrip.batch.briefing", name = "schedule-enabled",
        havingValue = "true", matchIfMissing = true)
public class BriefingScheduler {

    private final BriefingLauncher launcher;

    @Scheduled(cron = "${enjoytrip.batch.briefing.cron}", zone = "Asia/Seoul")
    public void runDaily() {
        try {
            var result = launcher.launch(null, date -> { });
            log.info("Scheduled briefing {} execution {}: {}", result.reportDate(), result.executionId(),
                    result.disposition());
        } catch (ApiException e) {
            log.info("Scheduled briefing request returned {}", e.getStatus().value());
        } catch (RuntimeException e) {
            log.error("Scheduled briefing launch failed: {}", e.getClass().getSimpleName());
        }
    }
}
