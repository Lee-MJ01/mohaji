package com.ssafy.bu0305.batch.scheduler;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.function.Consumer;

import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.parameters.InvalidJobParametersException;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobExecutionAlreadyRunningException;
import org.springframework.batch.core.launch.JobInstanceAlreadyCompleteException;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.launch.JobRestartException;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.batch.config.BriefingProperties;
import com.ssafy.bu0305.batch.dao.MysqlNamedLock;
import com.ssafy.bu0305.exception.ApiException;

import lombok.RequiredArgsConstructor;

import static com.ssafy.bu0305.batch.tasklet.BriefingContext.CUTOFF;
import static com.ssafy.bu0305.batch.tasklet.BriefingContext.REPORT_DATE;

@Service
@RequiredArgsConstructor
public class BriefingLauncher {

    private final Job regionalTravelBriefingJob;
    private final JobRepository jobRepository;
    private final JobOperator jobOperator;
    private final MysqlNamedLock namedLock;
    private final Clock clock;

    public enum Disposition { STARTED, RESTARTED, ALREADY_COMPLETED }

    public record Result(LocalDate reportDate, long executionId, BatchStatus status, Disposition disposition) { }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public Result launch(String requestedDate, Consumer<LocalDate> audit) {
        var cutoff = LocalDateTime.now(clock.withZone(ZoneId.of("Asia/Seoul"))).truncatedTo(ChronoUnit.MICROS);
        var today = cutoff.toLocalDate();
        var date = requestedDate == null ? today : parseDate(requestedDate);
        if (date.isAfter(today)) {
            throw ApiException.badRequest("미래 날짜는 실행할 수 없어요.");
        }
        return namedLock.withLock("ssafy_trip.brief.launch." + date, 0, () -> {
            throw ApiException.conflict("같은 날짜의 브리핑 실행을 처리 중이에요.");
        }, () -> launchLocked(date, cutoff, audit));
    }

    private Result launchLocked(LocalDate date, LocalDateTime cutoff, Consumer<LocalDate> audit) {
        var params = new JobParametersBuilder().addString(REPORT_DATE, date.toString(), true);
        var last = jobRepository.getLastJobExecution(BriefingProperties.JOB_NAME, params.toJobParameters());
        if (last == null && !date.equals(cutoff.toLocalDate())) {
            throw ApiException.badRequest("실행 이력이 없는 과거 날짜는 시작할 수 없어요.");
        }
        if (last != null && (last.getStatus() == null
                || !date.toString().equals(last.getJobParameters().getString(REPORT_DATE)))) {
            throw recoveryRequired(last);
        }

        try {
            if (last == null) {
                audit.accept(date);
                var started = jobOperator.start(regionalTravelBriefingJob,
                        params.addLocalDateTime(CUTOFF, cutoff, false).toJobParameters());
                return result(date, started, Disposition.STARTED);
            }
            return switch (last.getStatus()) {
                case FAILED, STOPPED -> {
                    if (last.getJobParameters().getLocalDateTime(CUTOFF) == null) {
                        throw recoveryRequired(last);
                    }
                    audit.accept(date);
                    yield result(date, jobOperator.restart(last), Disposition.RESTARTED);
                }
                case COMPLETED -> {
                    audit.accept(date);
                    yield result(date, last, Disposition.ALREADY_COMPLETED);
                }
                case STARTING, STARTED, STOPPING -> throw ApiException.conflict("이미 브리핑을 실행 중이에요.");
                case ABANDONED, UNKNOWN -> throw recoveryRequired(last);
            };
        } catch (JobExecutionAlreadyRunningException | JobInstanceAlreadyCompleteException e) {
            throw ApiException.conflict("같은 날짜의 브리핑 상태가 바뀌었어요.");
        } catch (JobRestartException e) {
            if (last != null) {
                throw recoveryRequired(last);
            }
            throw ApiException.conflict("브리핑 실행 기록을 확인해 주세요.");
        } catch (InvalidJobParametersException e) {
            throw new IllegalStateException("BRIEFING_JOB_PARAMETERS_INVALID");
        }
    }

    private static LocalDate parseDate(String value) {
        if (!value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
            throw ApiException.badRequest("발행일은 YYYY-MM-DD 형식이어야 해요.");
        }
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            throw ApiException.badRequest("유효한 발행일을 입력해 주세요.");
        }
    }

    private Result result(LocalDate date, JobExecution execution, Disposition disposition) {
        return new Result(date, execution.getId(), execution.getStatus(), disposition);
    }

    private ApiException recoveryRequired(JobExecution execution) {
        return ApiException.conflict("브리핑 실행 기록을 확인해 주세요. 실행 ID " + execution.getId());
    }
}
