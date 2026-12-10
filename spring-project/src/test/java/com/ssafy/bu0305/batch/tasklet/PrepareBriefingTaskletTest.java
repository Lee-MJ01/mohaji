package com.ssafy.bu0305.batch.tasklet;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.batch.dao.BriefingMapper;
import com.ssafy.bu0305.batch.domain.BriefingRegion;

import static com.ssafy.bu0305.batch.tasklet.BriefingStepFixture.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class PrepareBriefingTaskletTest {
    private final BriefingMapper mapper = mock(BriefingMapper.class);
    private final PrepareBriefingTasklet tasklet = new PrepareBriefingTasklet(mapper);

    @Test
    void sameSnapshotRecreatesRanksAndKeepsOriginalRegionNames() {
        when(mapper.findByDate(CUTOFF.toLocalDate())).thenReturn(header(true, 2, 0));
        var a = article(1, "a", null);
        var b = article(2, "b", null);
        when(mapper.findCandidates(1)).thenReturn(List.of(b, a));
        var step = step();
        for (int i = 0; i < 2; i++) {
            tasklet.execute(step.createStepContribution(), null);
        }
        verify(mapper, times(2)).resetRanks(1);
        verify(mapper, times(2)).rankArticle(a.ranked("기사 a", 1));
        verify(mapper, times(2)).rankArticle(b.ranked("기사 b", 1));
        verify(mapper, times(2)).insertRegion(new BriefingRegion(1, 2, b.regionName(), 1,
                BriefingRegion.Mode.PENDING, null, null));
        verify(mapper, times(2)).setArticleCount(1, 2);
        assertThat(step.getExecutionContext().getString("briefing.regionCodes")).isEqualTo("1,2");
        assertThat(step.getExecutionContext().getInt("briefing.articleCount")).isEqualTo(2);
    }

    @Test
    void serializesEmptySelection() {
        when(mapper.findByDate(CUTOFF.toLocalDate())).thenReturn(header(true, 0, 0));
        var step = step();
        tasklet.execute(step.createStepContribution(), null);
        assertThat(step.getExecutionContext().getString("briefing.regionCodes")).isEmpty();
        assertThat(step.getExecutionContext().getInt("briefing.articleCount")).isZero();
        verify(mapper, never()).insertRegion(any());
    }
}
