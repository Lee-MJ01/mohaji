package com.ssafy.bu0305.batch.tasklet;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.ssafy.bu0305.batch.config.BriefingProperties;
import com.ssafy.bu0305.batch.dao.BriefingMapper;
import com.ssafy.bu0305.batch.domain.DailyBriefing;
import com.ssafy.bu0305.batch.pdf.BriefingPdfRenderer;
import com.ssafy.bu0305.batch.pdf.BriefingReportStore;

import static com.ssafy.bu0305.batch.tasklet.BriefingStepFixture.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class RenderBriefingTaskletTest {

    @TempDir Path directory;

    @Test
    void reusesSameFileNameAfterDbFailureAndSkipsMatchingPublishedPdf() throws IOException {
        var mapper = mock(BriefingMapper.class);
        var props = new BriefingProperties(directory, "", Duration.ZERO);
        var store = new BriefingReportStore(props, new BriefingPdfRenderer(props));
        var tasklet = new RenderBriefingTasklet(mapper, store, transactions(), CLOCK);
        var header = new AtomicReference<>(header(true, 0, 0));
        when(mapper.findByDate(CUTOFF.toLocalDate())).thenAnswer(call -> header.get());
        doThrow(new IllegalStateException("DB failure")).doAnswer(call -> {
            header.set(new DailyBriefing(1, CUTOFF.toLocalDate(), 4, CUTOFF, CUTOFF, 4, 0, 0, 0,
                    call.getArgument(1), call.getArgument(2), CUTOFF));
            return null;
        }).when(mapper).markRendered(eq(1L), anyString(), anyString(), eq(CUTOFF));
        assertThatThrownBy(() -> tasklet.execute(step().createStepContribution(), null)).hasMessage("DB failure");
        assertThat(directory.resolve("briefing-2026-12-10.pdf")).exists();
        tasklet.execute(step().createStepContribution(), null);
        tasklet.execute(step().createStepContribution(), null);
        verify(mapper, times(2)).markRendered(eq(1L), eq("briefing-2026-12-10.pdf"), anyString(), eq(CUTOFF));
        assertThat(store.matches(header.get())).isTrue();
        try (var files = Files.list(directory)) {
            assertThat(files.map(path -> path.getFileName().toString())).containsExactly("briefing-2026-12-10.pdf");
        }
    }
}
