package com.ssafy.bu0305.batch.tasklet;

import java.util.concurrent.CancellationException;

import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.StepContribution;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import com.ssafy.bu0305.batch.ai.BriefingSummarizer;
import com.ssafy.bu0305.batch.dao.BriefingMapper;
import com.ssafy.bu0305.batch.domain.BriefingRegion;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import static com.ssafy.bu0305.batch.tasklet.BriefingContext.*;

@Slf4j
@Component
@RequiredArgsConstructor
public class SummarizeRegionsTasklet implements Tasklet {

    private final BriefingMapper mapper;
    private final BriefingSummarizer summarizer;
    private final TransactionTemplate briefingTransaction;

    @Override
    public RepeatStatus execute(StepContribution contribution, ChunkContext chunkContext) {
        var step = contribution.getStepExecution();
        var prepared = briefingTransaction.execute(status -> prepared(mapper, step));
        for (var region : prepared.regions()) {
            if (region.summaryMode() != BriefingRegion.Mode.PENDING) {
                continue;
            }
            if (Thread.currentThread().isInterrupted()) {
                throw new CancellationException("Briefing summarization interrupted");
            }
            var result = summarizer.summarize(prepared.header().reportDate(), region,
                    prepared.articlesByRegion().get(region.regionCode()));
            if (Thread.currentThread().isInterrupted()) {
                throw new CancellationException("Briefing summarization interrupted");
            }
            briefingTransaction.executeWithoutResult(status -> require(mapper.finishRegion(result) == 1));
            if (result.summaryMode() == BriefingRegion.Mode.FALLBACK) {
                log.info("Briefing execution {} region {}: {}", step.getJobExecutionId(), region.regionCode(),
                        result.reasonCode());
            }
        }
        var regions = briefingTransaction.execute(status -> mapper.findRegions(prepared.header().briefingId()));
        require(codes(regions).equals(codes(prepared.regions())));
        var counts = finalCounts(regions);
        step.getExecutionContext().putInt(AI, counts.ai());
        step.getExecutionContext().putInt(FALLBACK, counts.fallback());
        return RepeatStatus.FINISHED;
    }

}
