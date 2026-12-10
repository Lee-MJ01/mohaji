package com.ssafy.bu0305.batch.tasklet;

import java.io.IOException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.StepContribution;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import com.ssafy.bu0305.batch.dao.BriefingMapper;
import com.ssafy.bu0305.batch.pdf.BriefingReportStore;

import lombok.RequiredArgsConstructor;

import static com.ssafy.bu0305.batch.tasklet.BriefingContext.*;

@Component
@RequiredArgsConstructor
public class RenderBriefingTasklet implements Tasklet {

    private final BriefingMapper mapper;
    private final BriefingReportStore reports;
    private final TransactionTemplate briefingTransaction;
    private final Clock clock;

    @Override
    public RepeatStatus execute(StepContribution contribution, ChunkContext chunkContext) throws IOException {
        var step = contribution.getStepExecution();
        var prepared = briefingTransaction.execute(status -> prepared(mapper, step));
        var context = step.getJobExecution().getExecutionContext();
        var counts = finalCounts(prepared.regions());
        check(context, AI, counts.ai());
        check(context, FALLBACK, counts.fallback());

        var header = prepared.header();
        if (header.renderedAt() == null || !reports.matches(header)) {
            var published = reports.publish(header, prepared.regions(), prepared.articlesByRegion());
            var now = LocalDateTime.now(clock.withZone(ZoneId.of("Asia/Seoul"))).truncatedTo(ChronoUnit.MICROS);
            briefingTransaction.executeWithoutResult(status ->
                    mapper.markRendered(header.briefingId(), published.name(), published.sha256(), now));
        }
        return RepeatStatus.FINISHED;
    }
}
