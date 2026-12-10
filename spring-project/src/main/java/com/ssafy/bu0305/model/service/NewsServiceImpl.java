package com.ssafy.bu0305.model.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.ssafy.bu0305.batch.dao.MysqlNamedLock;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.external.CrawlSnapshot;
import com.ssafy.bu0305.external.NewsCrawler;
import com.ssafy.bu0305.model.dto.News;
import com.ssafy.bu0305.model.dto.NewsSearch;
import com.ssafy.bu0305.model.dto.PageResponse;
import com.ssafy.bu0305.model.dto.Sido;
import com.ssafy.bu0305.model.mapper.NewsMapper;
import com.ssafy.bu0305.model.mapper.RegionMapper;
import com.ssafy.bu0305.util.PasswordUtil;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class NewsServiceImpl implements NewsService {

    private static final int MAX_SIZE = 50;
    private static final int KEEP_DAYS = 90;
    private static final String CRAWL_LOCK = "ssafy_trip.news.crawl";
    private static final List<String> GENERAL_KEYWORDS = List.of("여행", "관광", "축제");

    private final NewsMapper newsMapper;
    private final RegionMapper regionMapper;
    private final NewsCrawler crawler;
    private final MysqlNamedLock namedLock;
    private final TransactionTemplate briefingTransaction;

    /** 서버 시작 시 뉴스가 0건이면 1회 수집 (테스트·오프라인 환경에서는 false 로 끈다) */
    @Value("${enjoytrip.news.auto-crawl:true}")
    private boolean autoCrawl;

    @Override
    public PageResponse<News> list(NewsSearch cond) {
        cond.setPage(Math.max(cond.getPage(), 1));
        cond.setSize(Math.min(Math.max(cond.getSize(), 1), MAX_SIZE));
        String keyword = cond.getKeyword() == null ? "" : cond.getKeyword().trim();
        cond.setKeyword(keyword.isEmpty() ? null
                : keyword.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_"));
        int total = newsMapper.count(cond);
        List<News> items = total == 0 ? List.of() : newsMapper.selectList(cond);
        return new PageResponse<>(items, total, cond.getPage(), cond.getSize());
    }

    @Override
    public int crawl() {
        return crawlOnce(0).inserted();
    }

    @Override
    public CrawlSnapshot crawlSnapshot() {
        return crawlOnce(180).snapshot();
    }

    private CrawlRun crawlOnce(int waitSeconds) {
        return namedLock.withLock(CRAWL_LOCK, waitSeconds, () -> {
            throw ApiException.conflict("이미 수집 중이에요.");
        }, this::collectFeeds);
    }

    private CrawlRun collectFeeds() {
        List<Sido> regions = regionMapper.selectSidos().stream()
                .sorted(Comparator.comparingInt(Sido::getSidoCode)).toList();
        List<Feed> feeds = new ArrayList<>();
        GENERAL_KEYWORDS.forEach(keyword -> feeds.add(new Feed(keyword, null, "전국")));
        regions.forEach(region -> feeds.add(new Feed(shortName(region.getSidoName()) + " 여행",
                region.getSidoCode(), region.getSidoName())));
        List<CrawlSnapshot.Observation> observations = new ArrayList<>();
        int inserted = 0;
        int failures = 0;
        for (Feed feed : feeds) {
            if (Thread.currentThread().isInterrupted()) {
                throw new CancellationException("News collection interrupted");
            }
            if (feed != feeds.getFirst()) {
                pauseBetweenFeeds();
            }
            var fetched = crawler.fetchResult(feed.keyword(), feed.code());
            if (Thread.currentThread().isInterrupted()) {
                throw new CancellationException("News collection interrupted");
            }
            if (!fetched.success()) {
                failures++;
                continue;
            }
            var articles = fetched.items().stream().filter(news -> NewsCrawler.validLink(news.getLink())).toList();
            if (!articles.isEmpty()) {
                articles.forEach(news -> {
                    news.setLinkHash(PasswordUtil.hash(news.getLink()));
                    observations.add(new CrawlSnapshot.Observation(feed.code() == null ? 0 : feed.code(),
                            feed.name(), news));
                });
                inserted += briefingTransaction.execute(status -> articles.stream().mapToInt(newsMapper::insertIgnore).sum());
            }
        }
        log.info("뉴스 수집 완료: 새 기사 {}건, 실패 피드 {}개", inserted, failures);
        return new CrawlRun(inserted, new CrawlSnapshot(observations, feeds.size(), failures, regions.size()));
    }

    void pauseBetweenFeeds() {
        try {
            Thread.sleep(1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CancellationException("News collection interrupted");
        }
    }

    private record Feed(String keyword, Integer code, String name) { }
    private record CrawlRun(int inserted, CrawlSnapshot snapshot) { }

    /** 세종특별자치시 → 세종, 강원특별자치도 → 강원 처럼 검색어용 짧은 이름 */
    static String shortName(String name) {
        return name.replace("특별자치시", "").replace("특별자치도", "").replace("광역시", "");
    }

    // ---------- 스케줄 ----------

    private void crawlOnStartup() {
        try {
            crawl();
        } catch (ApiException e) {
            log.info("뉴스 수집 건너뜀 : {}", e.getMessage());
        }
    }

    /** 90일 지난 기사 정리 */
    @Scheduled(cron = "0 30 3 * * *", zone = "Asia/Seoul")
    public void cleanup() {
        log.info("오래된 뉴스 {}건 삭제", newsMapper.deleteOlderThan(KEEP_DAYS));
    }

    /** 첫 기동 시 뉴스가 없으면 별도 스레드에서 한 번 수집 (기동을 늦추지 않는다) */
    @EventListener(ApplicationReadyEvent.class)
    public void initialCrawl() {
        if (autoCrawl && newsMapper.countAll() == 0) {
            CompletableFuture.runAsync(this::crawlOnStartup);
        }
    }
}
