package com.ssafy.bu0305.batch.tasklet;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;

import org.springframework.batch.core.step.StepContribution;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import com.ssafy.bu0305.batch.dao.BriefingMapper;
import com.ssafy.bu0305.batch.domain.BriefingArticle;
import com.ssafy.bu0305.external.CrawlSnapshot;
import com.ssafy.bu0305.external.NewsCrawler;
import com.ssafy.bu0305.model.service.NewsService;

import lombok.RequiredArgsConstructor;

import static com.ssafy.bu0305.batch.tasklet.BriefingContext.*;

@Component
@RequiredArgsConstructor
public class CollectNewsTasklet implements Tasklet {

    private final BriefingMapper mapper;
    private final NewsService news;
    private final TransactionTemplate briefingTransaction;
    private final Clock clock;

    @Override
    public RepeatStatus execute(StepContribution contribution, ChunkContext chunkContext) {
        var step = contribution.getStepExecution();
        var params = step.getJobParameters();
        var date = LocalDate.parse(params.getString(REPORT_DATE));
        var cutoff = params.getLocalDateTime(CUTOFF);
        long instanceId = step.getJobExecution().getJobInstanceId();
        require(cutoff != null && cutoff.toLocalDate().equals(date));
        var header = briefingTransaction.execute(status -> {
            mapper.insertHeader(date, instanceId, cutoff);
            return mapper.findByDate(date);
        });
        require(header != null && header.jobInstanceId() == instanceId && cutoff.equals(header.cutoffAt()));
        int fetched = header.fetchedCount();
        if (header.collectedAt() == null) {
            var snapshot = news.crawlSnapshot();
            if (snapshot.regionCount() == 0 || snapshot.feeds() <= snapshot.failedFeeds()) {
                throw new IllegalStateException("BRIEFING_FEEDS_UNAVAILABLE");
            }
            fetched = snapshot.observations().size();
            var candidates = candidates(header.briefingId(), snapshot);
            var now = LocalDateTime.now(clock.withZone(ZoneId.of("Asia/Seoul"))).truncatedTo(ChronoUnit.MICROS);
            briefingTransaction.executeWithoutResult(status -> {
                if (!candidates.isEmpty()) {
                    mapper.insertArticles(candidates);
                }
                mapper.markCollected(header.briefingId(), now, snapshot.feeds(), snapshot.failedFeeds(),
                        snapshot.observations().size());
            });
        }
        step.getExecutionContext().putLong(ID, header.briefingId());
        step.getExecutionContext().putInt(FETCHED, fetched);
        return RepeatStatus.FINISHED;
    }

    private List<BriefingArticle> candidates(long id, CrawlSnapshot snapshot) {
        var unique = new LinkedHashMap<CandidateKey, BriefingArticle>();
        for (var observation : snapshot.observations()) {
            var article = observation.news();
            if (NewsCrawler.validLink(article.getLink())) {
                var key = new CandidateKey(observation.regionCode(), article.getLinkHash());
                unique.putIfAbsent(key, new BriefingArticle(id, observation.regionCode(), observation.regionName(),
                        article.getLinkHash(), article.getLink(), article.getTitle(), article.getSource(),
                        article.getSummary(), article.getPublishedAt(), null, null));
            }
        }
        return List.copyOf(unique.values());
    }

    private record CandidateKey(int regionCode, String hash) { }
}
