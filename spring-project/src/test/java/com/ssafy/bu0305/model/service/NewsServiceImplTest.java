package com.ssafy.bu0305.model.service;

import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.ssafy.bu0305.batch.dao.MysqlNamedLock;
import com.ssafy.bu0305.external.NewsCrawler;
import com.ssafy.bu0305.external.NewsCrawler.FetchResult;
import com.ssafy.bu0305.model.dto.News;
import com.ssafy.bu0305.model.dto.Sido;
import com.ssafy.bu0305.model.mapper.NewsMapper;
import com.ssafy.bu0305.model.mapper.RegionMapper;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class NewsServiceImplTest {

    private final NewsMapper news = mock(NewsMapper.class);
    private final RegionMapper regions = mock(RegionMapper.class);
    private final NewsCrawler crawler = mock(NewsCrawler.class);
    private final MysqlNamedLock locks = mock(MysqlNamedLock.class);
    private final NewsServiceImpl service = spy(new NewsServiceImpl(news, regions, crawler, locks,
            new TransactionTemplate(mock(PlatformTransactionManager.class))));

    @BeforeEach
    void setup() {
        when(locks.withLock(eq("ssafy_trip.news.crawl"), anyInt(), any(), any()))
                .thenAnswer(call -> call.<Supplier<?>>getArgument(3).get());
        doNothing().when(service).pauseBetweenFeeds();
        Sido sido = new Sido();
        sido.setSidoName("부산광역시");
        sido.setSidoCode(26);
        when(regions.selectSidos()).thenReturn(List.of(sido));
        when(crawler.fetchResult(anyString(), nullable(Integer.class))).thenReturn(new FetchResult(true, List.of()));
    }

    @Test
    void retainsCrossFeedObservationEvenWhenInsertIgnoresDuplicate() {
        News article = article();
        when(crawler.fetchResult("여행", null)).thenReturn(new FetchResult(true, List.of(article)));
        when(crawler.fetchResult("부산 여행", 26)).thenReturn(new FetchResult(true, List.of(article)));
        when(crawler.fetchResult("축제", null)).thenReturn(new FetchResult(false, List.of()));
        when(news.insertIgnore(article)).thenReturn(1, 0);
        var snapshot = service.crawlSnapshot();
        assertThat(snapshot.feeds()).isEqualTo(4);
        assertThat(snapshot.failedFeeds()).isEqualTo(1);
        assertThat(snapshot.observations()).extracting(observation -> observation.regionCode()).containsExactly(0, 26);
        verify(news, times(2)).insertIgnore(article);
        verify(crawler, times(4)).fetchResult(anyString(), nullable(Integer.class));
    }

    @Test
    void manualCrawlReturnsNewInsertCount() {
        News article = article();
        when(crawler.fetchResult("여행", null)).thenReturn(new FetchResult(true, List.of(article)));
        when(news.insertIgnore(article)).thenReturn(1);
        assertThat(service.crawl()).isOne();
        assertThat(article.getLinkHash()).isEqualTo("613455beda145c1523cef08f987b5c83c87e7cb1290a3e08fb5d5a211c322f14");
        verify(locks).withLock(eq("ssafy_trip.news.crawl"), eq(0), any(), any());
    }

    @Test
    void collectionStopsOnInterruptAndCanRunAgain() {
        doCallRealMethod().when(service).pauseBetweenFeeds();
        when(crawler.fetchResult("여행", null)).thenAnswer(call -> {
            Thread.currentThread().interrupt();
            return new FetchResult(true, List.of());
        });
        try {
            assertThatThrownBy(service::crawl).isInstanceOf(CancellationException.class);
            verify(crawler, never()).fetchResult("관광", null);
        } finally {
            Thread.interrupted();
        }
        doNothing().when(service).pauseBetweenFeeds();
        doReturn(new FetchResult(true, List.of())).when(crawler).fetchResult("여행", null);
        assertThat(service.crawl()).isZero();
    }

    private News article() {
        News article = new News();
        article.setLink("https://example.org/news");
        return article;
    }
}
