package com.ssafy.bu0305.batch.pdf;

import java.awt.Font;
import java.awt.FontFormatException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import com.ssafy.bu0305.batch.config.BriefingProperties;
import com.ssafy.bu0305.batch.domain.BriefingArticle;
import com.ssafy.bu0305.batch.domain.BriefingRegion;
import com.ssafy.bu0305.batch.domain.DailyBriefing;
import com.ssafy.bu0305.external.NewsCrawler;

@Component
public class BriefingPdfRenderer {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final Resource template = new ClassPathResource("batch/briefing.xhtml");
    private final BriefingProperties properties;
    private final Resource bundledFont;

    @Autowired
    public BriefingPdfRenderer(BriefingProperties properties) {
        this(properties, new ClassPathResource("fonts/NanumGothic-Regular.ttf"));
    }

    BriefingPdfRenderer(BriefingProperties properties, Resource bundledFont) {
        this.properties = properties;
        this.bundledFont = bundledFont;
    }

    public void render(DailyBriefing header, List<BriefingRegion> regions,
                       Map<Integer, List<BriefingArticle>> articles, OutputStream out) throws IOException {
        var doc = document(header, regions, articles);
        byte[] font = fontFor(doc.text());
        var builder = new PdfRendererBuilder();
        builder.withHtmlContent(doc.outerHtml(), null);
        builder.useFont(() -> new ByteArrayInputStream(font), "BriefingKR");
        byte[] cjk = new ClassPathResource("fonts/DroidSansFallback.ttf").getContentAsByteArray();
        builder.useFont(() -> new ByteArrayInputStream(cjk), "BriefingCJK");
        builder.toStream(out);
        builder.run();
    }

    private Document document(DailyBriefing header, List<BriefingRegion> regions,
                             Map<Integer, List<BriefingArticle>> articles) throws IOException {
        var doc = Jsoup.parse(template.getContentAsString(StandardCharsets.UTF_8), "", Parser.xmlParser());
        doc.outputSettings().syntax(Document.OutputSettings.Syntax.xml).charset(StandardCharsets.UTF_8);
        doc.getElementById("date").text("발행일 " + header.reportDate());
        doc.getElementById("cutoff").text("수집 기준 " + header.cutoffAt().format(TIME) + " (서울)");
        doc.getElementById("counts").text("선정 기사 " + header.articleCount() + "건 · 실패 피드 " + header.failedFeeds() + "개");
        if (!regions.isEmpty()) {
            doc.getElementById("empty").remove();
        }
        var content = doc.getElementById("regions");
        for (var region : regions) {
            var section = content.appendElement("div");
            section.appendElement("h2").text(region.regionName() + " · 지역 검색 결과");
            boolean ai = region.summaryMode() == BriefingRegion.Mode.AI;
            section.appendElement("p").addClass("summary-mode")
                    .text(ai ? "AI 요약" : "기사 제목 목록 (" + region.reasonCode() + ")");
            for (String line : region.summaryText().lines().toList()) {
                section.appendElement("p").addClass("summary").text(line);
            }
            for (var article : articles.get(region.regionCode())) {
                appendEvidence(section, article);
            }
        }
        return doc;
    }

    private void appendEvidence(Element section, BriefingArticle article) {
        var evidence = section.appendElement("div").addClass("evidence");
        evidence.appendElement("p").text("[" + article.rankNo() + "] " + article.cleanTitle());
        String source = article.source() == null || article.source().isBlank() ? "출처 미표기" : article.source();
        String time = article.publishedAt() == null ? "발행 시각 미표기" : article.publishedAt().format(TIME);
        var line = evidence.appendElement("p").addClass("source").text(source + " · " + time + " · ");
        if (NewsCrawler.validLink(article.link())) {
            line.appendElement("a").attr("href", article.link()).text("원문 링크");
        }
    }

    private byte[] fontFor(String text) throws IOException {
        if (properties.fontPath() != null && !properties.fontPath().isBlank()) {
            try {
                byte[] custom = Files.readAllBytes(Path.of(properties.fontPath()));
                if (coversHangul(custom, text)) {
                    return custom;
                }
            } catch (IOException | IllegalArgumentException ignored) {
                // Try the bundled font next.
            }
        }
        try {
            byte[] bundled = bundledFont.getContentAsByteArray();
            if (coversHangul(bundled, text)) {
                return bundled;
            }
        } catch (IOException ignored) {
            // Report the same failure code for missing and unreadable files.
        }
        throw new IOException("PDF_FONT_UNAVAILABLE");
    }

    private boolean coversHangul(byte[] bytes, String text) {
        try {
            var font = Font.createFont(Font.TRUETYPE_FONT, new ByteArrayInputStream(bytes));
            return text.codePoints().filter(cp -> Character.UnicodeScript.of(cp) == Character.UnicodeScript.HANGUL)
                    .allMatch(font::canDisplay);
        } catch (FontFormatException | IOException e) {
            return false;
        }
    }
}
