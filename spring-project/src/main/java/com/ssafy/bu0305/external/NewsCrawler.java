package com.ssafy.bu0305.external;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.model.dto.News;

import lombok.extern.slf4j.Slf4j;

/** Google 뉴스 RSS 검색 결과를 내려받아 파싱 (공개 피드만 사용, 본문은 저장하지 않고 원문 링크로 이동) */
@Slf4j
@Component
public class NewsCrawler {

    private static final String RSS = "https://news.google.com/rss/search?q=%s&hl=ko&gl=KR&ceid=KR:ko";
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    /** 키워드 하나의 RSS 를 내려받아 파싱 (네트워크 실패 시 빈 목록) */
    public List<News> fetch(String keyword, Integer sidoCode) {
        return fetchResult(keyword, sidoCode).items();
    }

    public record FetchResult(boolean success, List<News> items) { }

    public FetchResult fetchResult(String keyword, Integer sidoCode) {
        try {
            String url = String.format(RSS, URLEncoder.encode(keyword, StandardCharsets.UTF_8));
            Document doc = Jsoup.connect(url).userAgent("EnjoyTrip/1.0 (SSAFY study project)")
                    .timeout(5000).parser(Parser.xmlParser()).get();
            return new FetchResult(true, parse(doc, keyword, sidoCode));
        } catch (IOException e) {
            log.warn("뉴스 피드 수집 실패: {}", keyword);
            return new FetchResult(false, List.of());
        }
    }

    public static boolean validLink(String link) {
        if (link == null || link.codePointCount(0, link.length()) > 700) {
            return false;
        }
        try {
            URI uri = URI.create(link);
            return uri.getHost() != null && uri.getUserInfo() == null
                    && ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** 테스트 가능한 순수 파싱 */
    List<News> parse(Document doc, String keyword, Integer sidoCode) {
        return doc.select("item").stream().limit(20).map(it -> {
            News n = new News();
            n.setTitle(cut(text(it, "title"), 300));
            n.setLink(text(it, "link"));
            n.setSource(cut(text(it, "source"), 100));
            n.setSummary(cut(Jsoup.parse(text(it, "description")).text(), 1000));
            n.setPublishedAt(parseRfc1123(text(it, "pubDate"))); // RFC_1123 → Asia/Seoul, 실패하면 null
            n.setKeyword(keyword);
            n.setSidoCode(sidoCode);
            return n;
        }).filter(n -> n.getLink() != null && !n.getLink().isBlank()).toList();
    }

    private static String text(Element parent, String tag) {
        Element e = parent.selectFirst(tag);
        return e == null ? "" : e.text().trim();
    }

    private static String cut(String s, int max) {
        return s == null || s.codePointCount(0, s.length()) <= max ? s : s.substring(0, s.offsetByCodePoints(0, max));
    }

    private static LocalDateTime parseRfc1123(String s) {
        try {
            return ZonedDateTime.parse(s, DateTimeFormatter.RFC_1123_DATE_TIME).withZoneSameInstant(SEOUL).toLocalDateTime();
        } catch (RuntimeException e) {
            return null;
        }
    }
}
