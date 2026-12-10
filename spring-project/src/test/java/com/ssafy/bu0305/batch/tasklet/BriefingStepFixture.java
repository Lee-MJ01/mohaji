package com.ssafy.bu0305.batch.tasklet;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.JobInstance;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.ssafy.bu0305.batch.domain.BriefingArticle;
import com.ssafy.bu0305.batch.domain.DailyBriefing;

import static org.mockito.Mockito.mock;

final class BriefingStepFixture {

    static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-09T21:00:00Z"), ZoneId.of("Asia/Seoul"));
    static final LocalDateTime CUTOFF = LocalDateTime.now(CLOCK);

    static StepExecution step() {
        var params = new JobParametersBuilder().addString("reportDate", "2026-12-10")
                .addLocalDateTime("cutoffKst", CUTOFF, false).toJobParameters();
        return new StepExecution(9, "step", new JobExecution(8, new JobInstance(4, "job"), params));
    }

    static TransactionTemplate transactions() {
        return new TransactionTemplate(mock(PlatformTransactionManager.class));
    }

    static DailyBriefing header(boolean collected, int fetched, int selected) {
        return new DailyBriefing(1, CUTOFF.toLocalDate(), 4, CUTOFF, collected ? CUTOFF : null,
                4, 0, fetched, selected, null, null, null);
    }

    static BriefingArticle article(int code, String hash, Integer rank) {
        return new BriefingArticle(1, code, "수집 지역 " + code, hash, "https://example.org/" + hash,
                "기사 " + hash, "출처", "발췌", CUTOFF.minusHours(1), rank == null ? null : "기사 " + hash, rank);
    }

    private BriefingStepFixture() { }
}
