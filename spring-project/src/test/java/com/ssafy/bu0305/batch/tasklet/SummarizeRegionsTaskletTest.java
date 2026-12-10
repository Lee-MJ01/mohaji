package com.ssafy.bu0305.batch.tasklet;

import java.util.List;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.batch.ai.BriefingSummarizer;
import com.ssafy.bu0305.batch.dao.BriefingMapper;
import com.ssafy.bu0305.batch.domain.BriefingRegion;
import com.ssafy.bu0305.batch.domain.BriefingRegion.Mode;

import static com.ssafy.bu0305.batch.tasklet.BriefingStepFixture.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class SummarizeRegionsTaskletTest {

    private final BriefingMapper mapper = mock(BriefingMapper.class);
    private final BriefingSummarizer summarizer = mock(BriefingSummarizer.class);
    private final SummarizeRegionsTasklet tasklet = new SummarizeRegionsTasklet(mapper, summarizer, transactions());

    @Test
    void keepsCommittedRegionAndRetriesOnlyPendingRegionAfterWriteFailure() throws Exception {
        when(mapper.findByDate(CUTOFF.toLocalDate())).thenReturn(header(true, 2, 2));
        var a = article(1, "a", 1);
        var b = article(2, "b", 1);
        when(mapper.findRanked(1)).thenReturn(List.of(a, b));
        var stored = new TreeMap<Integer, BriefingRegion>();
        var aPending = region(1, Mode.PENDING, null);
        var bPending = region(2, Mode.PENDING, null);
        var aDone = region(1, Mode.AI, null);
        var bDone = region(2, Mode.FALLBACK, "MODEL_ERROR");
        stored.put(1, aPending);
        stored.put(2, bPending);
        when(mapper.findRegions(1)).thenAnswer(call -> List.copyOf(stored.values()));
        when(summarizer.summarize(CUTOFF.toLocalDate(), aPending, List.of(a))).thenReturn(aDone);
        when(summarizer.summarize(CUTOFF.toLocalDate(), bPending, List.of(b))).thenReturn(bDone);
        when(mapper.finishRegion(aDone)).thenAnswer(call -> {
            stored.put(1, aDone);
            return 1;
        });
        when(mapper.finishRegion(bDone)).thenThrow(new IllegalStateException("DB failure"))
                .thenAnswer(call -> {
                    stored.put(2, bDone);
                    return 1;
                });
        assertThatThrownBy(() -> tasklet.execute(step().createStepContribution(), null)).hasMessage("DB failure");
        assertThat(stored.values()).containsExactly(aDone, bPending);
        var retry = step();
        tasklet.execute(retry.createStepContribution(), null);
        assertThat(stored.values()).containsExactly(aDone, bDone);
        verify(summarizer, times(1)).summarize(CUTOFF.toLocalDate(), aPending, List.of(a));
        verify(summarizer, times(2)).summarize(CUTOFF.toLocalDate(), bPending, List.of(b));
        assertThat(retry.getExecutionContext().getInt("briefing.aiCount")).isOne();
        assertThat(retry.getExecutionContext().getInt("briefing.fallbackCount")).isOne();
    }

    @Test
    void emptyDayNeverCallsModel() throws Exception {
        when(mapper.findByDate(CUTOFF.toLocalDate())).thenReturn(header(true, 0, 0));
        var step = step();
        tasklet.execute(step.createStepContribution(), null);
        assertThat(step.getExecutionContext().getInt("briefing.aiCount")).isZero();
        assertThat(step.getExecutionContext().getInt("briefing.fallbackCount")).isZero();
        verifyNoInteractions(summarizer);
    }

    private BriefingRegion region(int code, Mode mode, String reason) {
        return new BriefingRegion(1, code, "지역", 1, mode, reason, mode == Mode.PENDING ? null : "요약");
    }
}
