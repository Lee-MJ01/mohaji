package com.ssafy.bu0305.batch.tasklet;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.batch.dao.BriefingMapper;
import com.ssafy.bu0305.external.CrawlSnapshot;
import com.ssafy.bu0305.external.CrawlSnapshot.Observation;
import com.ssafy.bu0305.model.dto.News;
import com.ssafy.bu0305.model.service.NewsService;

import static com.ssafy.bu0305.batch.tasklet.BriefingStepFixture.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class CollectNewsTaskletTest {
    private final BriefingMapper mapper = mock(BriefingMapper.class);
    private final NewsService crawl = mock(NewsService.class);
    private final CollectNewsTasklet tasklet = new CollectNewsTasklet(mapper, crawl, transactions(), CLOCK);

    @Test
    void commitsPartialSnapshotAndRestoresContextOnReentry() {
        var step = step();
        var date = CUTOFF.toLocalDate();
        when(mapper.findByDate(date)).thenReturn(header(false, 0, 0), header(true, 2, 0));
        var article = new News();
        article.setLink("https://example.org/a");
        article.setLinkHash("a");
        article.setTitle("기사");
        var item = new Observation(1, "당시 지역", article);
        when(crawl.crawlSnapshot()).thenReturn(new CrawlSnapshot(List.of(item, item), 4, 1, 1));
        tasklet.execute(step.createStepContribution(), null);
        verify(mapper).insertHeader(date, 4, CUTOFF);
        verify(mapper).markCollected(1, CUTOFF, 4, 1, 2);
        verify(mapper).insertArticles(argThat(rows -> rows.size() == 1 && rows.getFirst().regionName().equals("당시 지역")));
        assertThat(step.getExecutionContext().getLong("briefing.id")).isEqualTo(1);
        var retry = step();
        tasklet.execute(retry.createStepContribution(), null);
        assertThat(retry.getExecutionContext().getInt("briefing.fetchedCount")).isEqualTo(2);
        verify(crawl, times(1)).crawlSnapshot();
    }

    @Test
    void failsWhenAllFeedsFailOrThereAreNoRegions() {
        when(mapper.findByDate(CUTOFF.toLocalDate())).thenReturn(header(false, 0, 0));
        when(crawl.crawlSnapshot()).thenReturn(new CrawlSnapshot(List.of(), 4, 4, 1),
                new CrawlSnapshot(List.of(), 3, 0, 0));
        for (int i = 0; i < 2; i++) {
            assertThatThrownBy(() -> tasklet.execute(step().createStepContribution(), null))
                    .hasMessage("BRIEFING_FEEDS_UNAVAILABLE");
        }
        verify(mapper, never()).markCollected(anyLong(), any(), anyInt(), anyInt(), anyInt());
    }

    @Test
    void commitsEmptySuccessfulSnapshot() {
        when(mapper.findByDate(CUTOFF.toLocalDate())).thenReturn(header(false, 0, 0));
        when(crawl.crawlSnapshot()).thenReturn(new CrawlSnapshot(List.of(), 4, 0, 1));
        tasklet.execute(step().createStepContribution(), null);
        verify(mapper, never()).insertArticles(anyList());
        verify(mapper).markCollected(1, CUTOFF, 4, 0, 0);
    }
}
