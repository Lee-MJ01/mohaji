package com.ssafy.bu0305.model.service;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.ssafy.bu0305.exception.ApiException;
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
    private static final List<String> GENERAL_KEYWORDS = List.of("여행", "관광", "축제");

    private final NewsMapper newsMapper;
    private final RegionMapper regionMapper;
    private final NewsCrawler crawler;

    /** 서버 시작 시 뉴스가 0건이면 1회 수집 (테스트·오프라인 환경에서는 false 로 끈다) */
    @Value("${enjoytrip.news.auto-crawl:true}")
    private boolean autoCrawl;

    /** 중복 실행 방지 (스케줄과 관리자 수동 수집이 겹치지 않게) */
    private final AtomicBoolean running = new AtomicBoolean(false);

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
        if (!running.compareAndSet(false, true)) {
            throw ApiException.conflict("이미 수집 중이에요.");
        }
        try {
            int inserted = 0;
            for (String keyword : GENERAL_KEYWORDS) {
                inserted += collect(keyword, null);
            }
            for (Sido s : regionMapper.selectSidos()) {
                inserted += collect(shortName(s.getSidoName()) + " 여행", s.getSidoCode());
            }
            log.info("뉴스 수집 완료 : 새 기사 {}건", inserted);
            return inserted;
        } finally {
            running.set(false);
        }
    }

    private int collect(String keyword, Integer sidoCode) {
        int inserted = 0;
        for (News n : crawler.fetch(keyword, sidoCode)) {
            n.setLinkHash(PasswordUtil.hash(n.getLink()));
            inserted += newsMapper.insertIgnore(n);
        }
        try {
            Thread.sleep(1000); // 요청 간 1초 간격
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return inserted;
    }

    /** 세종특별자치시 → 세종, 강원특별자치도 → 강원 처럼 검색어용 짧은 이름 */
    static String shortName(String name) {
        return name.replace("특별자치시", "").replace("특별자치도", "").replace("광역시", "");
    }

    // ---------- 스케줄 ----------

    @Scheduled(cron = "0 0 */6 * * *", zone = "Asia/Seoul")
    public void scheduledCrawl() {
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
            CompletableFuture.runAsync(this::scheduledCrawl);
        }
    }
}
