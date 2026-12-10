package com.ssafy.bu0305.batch.scheduler;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronExpression;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class BriefingSchedulerTest {

    private final BriefingLauncher launcher = mock(BriefingLauncher.class);

    @Test
    void conditionalBeanIsDisabledForTestsAndDoesNotRunOnStartup() {
        var context = new ApplicationContextRunner().withUserConfiguration(BriefingScheduler.class)
                .withBean(BriefingLauncher.class, () -> launcher);
        context.withPropertyValues("enjoytrip.batch.briefing.schedule-enabled=false")
                .run(result -> assertThat(result).doesNotHaveBean(BriefingScheduler.class));
        context.run(result -> assertThat(result).hasSingleBean(BriefingScheduler.class));
        verifyNoInteractions(launcher);
    }

    @Test
    void usesOneSixAmSeoulTriggerAndDelegatesToLauncher() throws Exception {
        var scheduled = BriefingScheduler.class.getDeclaredMethod("runDaily").getAnnotation(Scheduled.class);
        assertThat(scheduled.zone()).isEqualTo("Asia/Seoul");
        assertThat(scheduled.cron()).isEqualTo("${enjoytrip.batch.briefing.cron}");
        var cron = CronExpression.parse("0 0 6 * * *");
        assertThat(cron.next(LocalDateTime.parse("2026-12-10T06:00:00")))
                .isEqualTo(LocalDateTime.parse("2026-12-11T06:00:00"));
        when(launcher.launch(isNull(), any())).thenThrow(com.ssafy.bu0305.exception.ApiException.conflict("running"));
        new BriefingScheduler(launcher).runDaily();
        verify(launcher).launch(isNull(), any());
    }
}
