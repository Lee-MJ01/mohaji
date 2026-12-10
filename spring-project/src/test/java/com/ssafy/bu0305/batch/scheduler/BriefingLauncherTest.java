package com.ssafy.bu0305.batch.scheduler;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.function.Consumer;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.JobInstance;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.repository.JobRepository;

import com.ssafy.bu0305.batch.config.BriefingProperties;
import com.ssafy.bu0305.batch.dao.MysqlNamedLock;
import com.ssafy.bu0305.exception.ApiException;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class BriefingLauncherTest {

    private final Job job = mock(Job.class);
    private final JobRepository repository = mock(JobRepository.class);
    private final JobOperator operator = mock(JobOperator.class);
    private final MysqlNamedLock locks = mock(MysqlNamedLock.class);
    private final Consumer<LocalDate> audit = mock();
    private final LocalDate today = LocalDate.parse("2026-12-10");
    private final BriefingLauncher launcher = new BriefingLauncher(job, repository, operator, locks,
            Clock.fixed(Instant.parse("2026-12-09T15:00:00.123456789Z"), ZoneOffset.UTC));

    @BeforeEach
    void setup() {
        when(locks.withLock(anyString(), eq(0), any(), any())).thenAnswer(call -> call.<Supplier<?>>getArgument(3).get());
    }

    @Test
    void computesSeoulDateAtMidnightAndAuditsBeforeStart() throws Exception {
        when(operator.start(eq(job), any())).thenAnswer(call -> execution(1, BatchStatus.STARTING, call.getArgument(1)));
        var result = launcher.launch(null, audit);
        assertThat(result).isEqualTo(new BriefingLauncher.Result(today, 1, BatchStatus.STARTING,
                BriefingLauncher.Disposition.STARTED));
        var order = inOrder(repository, audit, operator);
        order.verify(repository).getLastJobExecution(BriefingProperties.JOB_NAME, parameters(today, false));
        order.verify(audit).accept(today);
        order.verify(operator).start(job, parameters(today, true));
    }

    @Test
    void invalidFutureAndUnseenPastAreRejectedBeforeAudit() {
        for (String value : new String[] {"", "2026-12-1", "2026-02-30", "2026-12-11", "2026-12-09"}) {
            assertThatThrownBy(() -> launcher.launch(value, audit)).isInstanceOfSatisfying(ApiException.class,
                    error -> assertThat(error.getStatus().value()).isEqualTo(400));
        }
        verifyNoInteractions(audit, operator);
    }

    @Test
    void completedDateReturnsExistingIdWithoutExecuting() {
        when(repository.getLastJobExecution(BriefingProperties.JOB_NAME, parameters(today, false)))
                .thenReturn(execution(4, BatchStatus.COMPLETED, parameters(today, true)));
        assertThat(launcher.launch(today.toString(), audit).disposition()).isEqualTo(
                BriefingLauncher.Disposition.ALREADY_COMPLETED);
        verifyNoInteractions(operator);
        verify(audit).accept(today);
    }

    @ParameterizedTest
    @EnumSource(value = BatchStatus.class, names = {"FAILED", "STOPPED"})
    void resumesPastDayWithItsOriginalCutoff(BatchStatus status) throws Exception {
        var previous = today.minusDays(1);
        var last = execution(4, status, parameters(previous, true));
        when(repository.getLastJobExecution(BriefingProperties.JOB_NAME, parameters(previous, false))).thenReturn(last);
        when(operator.restart(last)).thenReturn(execution(5, BatchStatus.STARTING, last.getJobParameters()));
        assertThat(launcher.launch(previous.toString(), audit)).isEqualTo(new BriefingLauncher.Result(previous, 5,
                BatchStatus.STARTING, BriefingLauncher.Disposition.RESTARTED));
        verify(audit).accept(previous);
        verify(operator).restart(last);
    }

    @ParameterizedTest
    @EnumSource(value = BatchStatus.class, names = {"STARTING", "STARTED", "STOPPING", "ABANDONED", "UNKNOWN"})
    void refusesConcurrentOrInconsistentExecutions(BatchStatus status) {
        when(repository.getLastJobExecution(BriefingProperties.JOB_NAME, parameters(today, false)))
                .thenReturn(execution(4, status, parameters(today, true)));
        assertThatThrownBy(() -> launcher.launch(null, audit)).isInstanceOfSatisfying(ApiException.class,
                error -> assertThat(error.getStatus().value()).isEqualTo(409));
        verifyNoInteractions(audit, operator);
    }

    @Test
    void auditFailurePreventsExecution() {
        doThrow(new IllegalStateException("audit failure")).when(audit).accept(today);
        assertThatThrownBy(() -> launcher.launch(null, audit)).hasMessage("audit failure");
        verifyNoInteractions(operator);
    }

    private JobParameters parameters(LocalDate date, boolean withCutoff) {
        var builder = new JobParametersBuilder().addString("reportDate", date.toString(), true);
        if (withCutoff) {
            builder.addLocalDateTime("cutoffKst", LocalDateTime.of(date, java.time.LocalTime.of(0, 0, 0, 123456000)), false);
        }
        return builder.toJobParameters();
    }

    private JobExecution execution(long id, BatchStatus status, JobParameters params) {
        var execution = new JobExecution(id, new JobInstance(1, BriefingProperties.JOB_NAME), params);
        execution.setStatus(status);
        return execution;
    }
}
