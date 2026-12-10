package com.ssafy.bu0305.batch.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.listener.ExecutionContextPromotionListener;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.boot.batch.autoconfigure.BatchTaskExecutor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import com.ssafy.bu0305.batch.tasklet.CollectNewsTasklet;
import com.ssafy.bu0305.batch.tasklet.PrepareBriefingTasklet;
import com.ssafy.bu0305.batch.tasklet.RenderBriefingTasklet;
import com.ssafy.bu0305.batch.tasklet.SummarizeRegionsTasklet;

import static com.ssafy.bu0305.batch.tasklet.BriefingContext.*;

@Configuration(proxyBeanMethods = false)
public class BriefingJobConfig {

    @Bean
    Job regionalTravelBriefingJob(JobRepository repository,
            @Qualifier("transactionManager") PlatformTransactionManager jdbcTransactionManager,
            CollectNewsTasklet collect, PrepareBriefingTasklet prepare, SummarizeRegionsTasklet summarize,
            RenderBriefingTasklet render) {
        var collectStep = new StepBuilder("collectNews", repository).tasklet(collect)
                .listener(promote(ID, FETCHED)).build();
        var prepareStep = new StepBuilder("prepareBriefing", repository).tasklet(prepare, jdbcTransactionManager)
                .listener(promote(REGIONS, ARTICLES)).build();
        var summarizeStep = new StepBuilder("summarizeRegions", repository).tasklet(summarize)
                .listener(promote(AI, FALLBACK)).build();
        var renderStep = new StepBuilder("renderBriefingPdf", repository).tasklet(render).build();
        return new JobBuilder(BriefingProperties.JOB_NAME, repository).start(collectStep).next(prepareStep)
                .next(summarizeStep).next(renderStep).build();
    }

    private ExecutionContextPromotionListener promote(String... keys) {
        var listener = new ExecutionContextPromotionListener();
        listener.setKeys(keys);
        return listener;
    }

    @Bean(destroyMethod = "close")
    @BatchTaskExecutor
    SimpleAsyncTaskExecutor briefingExecutor() {
        var executor = new SimpleAsyncTaskExecutor("briefing-");
        executor.setVirtualThreads(true);
        executor.setTaskTerminationTimeout(10_000);
        return executor;
    }

    @Bean
    TransactionTemplate briefingTransaction(@Qualifier("transactionManager") PlatformTransactionManager manager) {
        var transaction = new TransactionTemplate(manager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return transaction;
    }
}
