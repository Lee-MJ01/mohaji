package com.ssafy.bu0305.external;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.List;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.parser.Parser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import com.ssafy.bu0305.model.dto.News;

/** 네트워크 없이 저장해 둔 RSS XML(src/test/resources/rss-sample.xml)로 파싱만 검증 */
class NewsCrawlerTest {

    private final NewsCrawler crawler = new NewsCrawler();
    private List<News> news;

    @BeforeEach
    void parse() throws IOException {
        try (InputStream in = new ClassPathResource("rss-sample.xml").getInputStream()) {
            Document doc = Jsoup.parse(in, "UTF-8", "", Parser.xmlParser());
            news = crawler.parse(doc, "부산 여행", 6);
        }
    }

    @Test
    void 링크가_없는_항목은_건너뛰고_3건을_파싱한다() {
        assertEquals(3, news.size());
        assertTrue(news.stream().noneMatch(n -> n.getTitle().contains("링크가 없는")));
    }

    @Test
    void 제목_링크_출처_키워드_지역을_담는다() {
        News first = news.get(0);
        assertEquals("부산 겨울 바다 여행 코스 추천 - 여행뉴스", first.getTitle());
        assertEquals("https://news.example.com/articles/1001", first.getLink());
        assertEquals("여행뉴스", first.getSource());
        assertEquals("부산 여행", first.getKeyword());
        assertEquals(6, first.getSidoCode());
    }

    @Test
    void 요약의_HTML_태그는_제거한다() {
        String summary = news.get(0).getSummary();
        assertTrue(summary.contains("부산 겨울 바다 여행 코스"));
        assertTrue(!summary.contains("<a") && !summary.contains("<font"));
    }

    @Test
    void 발행일은_한국_시간으로_바꾸고_잘못된_날짜는_null() {
        assertEquals(LocalDateTime.of(2026, 11, 24, 12, 10), news.get(0).getPublishedAt()); // GMT 03:10 → KST 12:10
        assertNull(news.get(1).getPublishedAt());
        assertEquals(LocalDateTime.of(2026, 11, 23, 0, 30), news.get(2).getPublishedAt());  // GMT 15:30 → KST 다음 날 00:30
    }
}
