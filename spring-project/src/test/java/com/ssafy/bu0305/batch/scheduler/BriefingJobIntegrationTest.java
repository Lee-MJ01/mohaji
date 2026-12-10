package com.ssafy.bu0305.batch.scheduler;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.jsoup.Jsoup;
import org.jsoup.parser.Parser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.ReflectionTestUtils;

import com.ssafy.bu0305.batch.ai.BriefingSummarizer;
import com.ssafy.bu0305.batch.config.BriefingProperties;
import com.ssafy.bu0305.batch.dao.BriefingMapper;
import com.ssafy.bu0305.batch.dao.MysqlNamedLock;
import com.ssafy.bu0305.batch.domain.BriefingRegion;
import com.ssafy.bu0305.batch.pdf.BriefingPdfRenderer;
import com.ssafy.bu0305.batch.pdf.BriefingReportStore;
import com.ssafy.bu0305.external.CrawlSnapshot;
import com.ssafy.bu0305.external.NewsCrawler;
import com.ssafy.bu0305.model.dto.News;
import com.ssafy.bu0305.model.service.NewsServiceImpl;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.util.PasswordUtil;

import static org.assertj.core.api.Assertions.*;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.*;

@SpringBootTest
@EnabledIfSystemProperty(named = "briefing.mysql.integration", matches = "true")
class BriefingJobIntegrationTest {

    @TempDir static Path reportDir;
    private static final LocalDateTime CUTOFF = LocalDateTime.parse("2099-12-10T06:00:00");
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    @Autowired BriefingLauncher launcher;
    @Autowired JobRepository repository;
    @Autowired BriefingMapper mapper;
    @Autowired BriefingReportStore reports;
    @Autowired MysqlNamedLock locks;
    @Autowired JdbcTemplate jdbc;
    @Autowired ApplicationContext context;
    @MockitoBean Clock clock;
    @MockitoBean BriefingSummarizer summarizer;
    @MockitoSpyBean NewsServiceImpl news;
    @MockitoSpyBean BriefingPdfRenderer renderer;
    private boolean ownsFixtureDate;

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry props) {
        props.add("enjoytrip.batch.briefing.report-dir", () -> reportDir.toString());
    }

    @BeforeEach
    void setup() {
        var fixed = Clock.fixed(CUTOFF.atZone(SEOUL).toInstant(), SEOUL);
        when(clock.withZone(SEOUL)).thenReturn(fixed);
        assertThat(last()).as("Use an isolated database without an execution for the fixture date").isNull();
        assertThat(mapper.findByDate(CUTOFF.toLocalDate())).isNull();
        assertThat(context.getBeansOfType(BriefingScheduler.class)).isEmpty();
        assertThat(context.containsBean("jobLauncherApplicationRunner")).isFalse();
        ownsFixtureDate = true;
    }

    @AfterEach
    void cleanFixture() throws Exception {
        if (!ownsFixtureDate || last() == null) {
            return;
        }
        var execution = waitForEnd(last().getId());
        long instance = execution.getJobInstanceId();
        jdbc.update("DELETE FROM daily_briefings WHERE job_instance_id = ?", instance);
        repository.deleteJobInstance(execution.getJobInstance());
        Files.deleteIfExists(reportDir.resolve(BriefingReportStore.fileName(CUTOFF.toLocalDate())));
    }

    @Test
    void freshInstanceCompletesAllFourSteps() throws Exception {
        doReturn(snapshot()).when(news).crawlSnapshot();
        when(summarizer.summarize(any(), any(), anyList())).thenAnswer(call -> {
            BriefingRegion region = call.getArgument(1);
            return new BriefingRegion(region.briefingId(), region.regionCode(), region.regionName(),
                    region.articleCount(), BriefingRegion.Mode.FALLBACK, "NO_KEY", "[1] 지역 여행 기사");
        });
        var launched = launcher.launch(null, date -> { });
        var execution = waitForEnd(launched.executionId());
        assertThat(execution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(execution.getStepExecutions()).extracting(step -> step.getStepName())
                .containsExactlyInAnyOrder("collectNews", "prepareBriefing", "summarizeRegions", "renderBriefingPdf");
        assertThat(execution.getStepExecutions()).allMatch(step -> step.getStatus() == BatchStatus.COMPLETED);
        var header = mapper.findByDate(CUTOFF.toLocalDate());
        assertThat(mapper.findListing(header.briefingId()).status()).isEqualTo("COMPLETED");
        assertThat(mapper.findListing(header.briefingId()).fallbackCount()).isOne();
        try (var files = Files.list(reportDir)) {
            assertThat(files.map(path -> path.getFileName().toString())).containsExactly(header.pdfName());
        }
    }

    @Test
    void persistsContextAndResumesOnlyPdfWhileConcurrentRequestsAreRejected() throws Exception {
        var collectEntered = new CountDownLatch(1);
        var allowCollect = new CountDownLatch(1);
        var renderEntered = new CountDownLatch(1);
        var allowRender = new CountDownLatch(1);
        var snapshot = snapshot();
        doAnswer(call -> {
            collectEntered.countDown();
            assertThat(allowCollect.await(15, TimeUnit.SECONDS)).isTrue();
            return snapshot;
        }).when(news).crawlSnapshot();
        when(summarizer.summarize(any(), any(), anyList())).thenAnswer(call -> {
            BriefingRegion region = call.getArgument(1);
            return new BriefingRegion(region.briefingId(), region.regionCode(), region.regionName(),
                    region.articleCount(), BriefingRegion.Mode.AI, null, "지역 여행 기사 [1]");
        });
        doThrow(new IOException("simulated renderer failure")).doAnswer(call -> {
            renderEntered.countDown();
            assertThat(allowRender.await(15, TimeUnit.SECONDS)).isTrue();
            call.callRealMethod();
            return null;
        }).when(renderer).render(any(), anyList(), anyMap(), any(OutputStream.class));

        var first = launcher.launch(null, date -> { });
        try {
            assertThat(collectEntered.await(15, TimeUnit.SECONDS)).isTrue();
            assertConflict();
        } finally {
            allowCollect.countDown();
        }
        var failed = waitForEnd(first.executionId());
        assertThat(failed.getStatus()).isEqualTo(BatchStatus.FAILED);
        assertThat(failed.getStepExecutions()).hasSize(4);

        var second = launcher.launch(null, date -> { });
        try {
            assertThat(renderEntered.await(15, TimeUnit.SECONDS)).isTrue();
            assertConflict();
        } finally {
            allowRender.countDown();
        }
        var completed = waitForEnd(second.executionId());
        assertThat(completed.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(completed.getJobInstanceId()).isEqualTo(failed.getJobInstanceId());
        assertThat(repository.getJobExecutions(completed.getJobInstance())).hasSize(2);
        assertThat(completed.getStepExecutions()).extracting(step -> step.getStepName()).containsExactly("renderBriefingPdf");

        var header = mapper.findByDate(CUTOFF.toLocalDate());
        assertThat(completed.getExecutionContext().getLong("briefing.id")).isEqualTo(header.briefingId());
        assertThat(completed.getExecutionContext().getInt("briefing.fetchedCount")).isEqualTo(snapshot.observations().size());
        assertThat(completed.getExecutionContext().getString("briefing.regionCodes")).isEqualTo("26");
        assertThat(completed.getExecutionContext().getInt("briefing.articleCount")).isEqualTo(header.articleCount());
        assertThat(completed.getExecutionContext().getInt("briefing.aiCount")).isOne();
        assertThat(completed.getExecutionContext().getInt("briefing.fallbackCount")).isZero();
        assertThat(reports.matches(header)).isTrue();
        assertThat(mapper.findRanked(header.briefingId())).hasSize(header.articleCount());
        try (var pdf = Loader.loadPDF(reportDir.resolve(header.pdfName()).toFile())) {
            assertThat(new PDFTextStripper().getText(pdf)).contains("부산광역시", "지역 여행 기사 [1]");
        }
        verify(news).crawlSnapshot();
        verify(summarizer).summarize(any(), any(), anyList());
        assertThat(launcher.launch(null, date -> { }).executionId()).isEqualTo(second.executionId());
    }

    @Test
    void manualFeedCrawlSharesDatabaseLock() {
        locks.withLock("ssafy_trip.news.crawl", 0, () -> fail("fixture lock unavailable"), () -> {
            assertThatThrownBy(news::crawl).isInstanceOfSatisfying(ApiException.class,
                    error -> assertThat(error.getStatus().value()).isEqualTo(409));
            return null;
        });
    }

    private void assertConflict() {
        assertThatThrownBy(() -> launcher.launch(null, date -> { })).isInstanceOfSatisfying(ApiException.class,
                error -> assertThat(error.getStatus().value()).isEqualTo(409));
    }

    private JobExecution last() {
        var params = new JobParametersBuilder().addString("reportDate", CUTOFF.toLocalDate().toString())
                .toJobParameters();
        return repository.getLastJobExecution(BriefingProperties.JOB_NAME, params);
    }

    private JobExecution waitForEnd(long id) {
        await().atMost(Duration.ofSeconds(25)).until(() -> {
            var execution = repository.getJobExecution(id);
            return execution != null && execution.getEndTime() != null;
        });
        return repository.getJobExecution(id);
    }

    private CrawlSnapshot snapshot() throws IOException {
        var rss = new ClassPathResource("rss-sample.xml");
        try (var input = rss.getInputStream()) {
            var doc = Jsoup.parse(input, "UTF-8", "", Parser.xmlParser());
            List<News> articles = ReflectionTestUtils.invokeMethod(new NewsCrawler(), "parse", doc, "부산 여행", 26);
            articles.forEach(article -> {
                article.setLinkHash(PasswordUtil.hash(article.getLink()));
                if (article.getPublishedAt() != null) {
                    article.setPublishedAt(CUTOFF.minusHours(1));
                }
            });
            return new CrawlSnapshot(articles.stream().map(article -> new CrawlSnapshot.Observation(
                    26, "부산광역시", article)).toList(), 4, 0, 1);
        }
    }
}
