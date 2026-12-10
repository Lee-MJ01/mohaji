package com.ssafy.bu0305.batch.pdf;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionURI;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ByteArrayResource;

import com.ssafy.bu0305.batch.config.BriefingProperties;
import com.ssafy.bu0305.batch.domain.BriefingArticle;
import com.ssafy.bu0305.batch.domain.BriefingRegion;
import com.ssafy.bu0305.batch.domain.DailyBriefing;

import static org.assertj.core.api.Assertions.*;

class BriefingPdfRendererTest {

    @TempDir Path directory;
    private static final LocalDateTime CUTOFF = LocalDateTime.parse("2026-12-10T06:00:00");

    @Test
    void emptyDayHasOnePageAndEmbeddedKoreanFont() throws Exception {
        var props = properties("");
        var store = new BriefingReportStore(props, new BriefingPdfRenderer(props));
        var result = store.publish(header(0), List.of(), Map.of());
        try (var pdf = Loader.loadPDF(directory.resolve(result.name()).toFile())) {
            assertThat(pdf.getNumberOfPages()).isOne();
            assertThat(new PDFTextStripper().getText(pdf)).contains("해당 기간에 확인된 기사가 없습니다.");
            var resources = pdf.getPage(0).getResources();
            for (var name : resources.getFontNames()) {
                assertThat(resources.getFont(name).isEmbedded()).isTrue();
            }
        }
    }

    @Test
    void bundledFontCoversLongArticlesAndEscapesTextAndLinks() throws Exception {
        var corrupt = Files.writeString(directory.resolve("broken.ttf"), "invalid font");
        var props = properties(corrupt.toString());
        var store = new BriefingReportStore(props, new BriefingPdfRenderer(props));
        String title = "겨울 바다 & 체험 <안내> 心 子 行 16.3㎞ " + "겨울 바다와 함께하는 지역 여행 ".repeat(8);
        var article = article(26, title, "https://example.org/winter?a=1&b=2");
        var region = new BriefingRegion(1, 26, "부산광역시", 1, BriefingRegion.Mode.AI, null,
                "겨울 바다와 지역 여행 소식이 소개됐다. [1]");
        var result = store.publish(header(1), List.of(region), Map.of(26, List.of(article)));
        try (var pdf = Loader.loadPDF(directory.resolve(result.name()).toFile())) {
            assertThat(new PDFTextStripper().getText(pdf)).contains("겨울 바다 & 체험 <안내>", "心 子 行 16.3㎞",
                    "지역 검색 결과", "[1]");
            var annotations = pdf.getPage(0).getAnnotations();
            assertThat(annotations).anyMatch(annotation -> annotation instanceof PDAnnotationLink link
                    && link.getAction() instanceof PDActionURI uri && uri.getURI().equals(article.link()));
        }
    }

    @Test
    void unavailableFontsLeaveNoPdfOrTemporaryFile() throws Exception {
        var props = properties(directory.resolve("missing.ttf").toString());
        var renderer = new BriefingPdfRenderer(props, new ByteArrayResource(new byte[0]));
        var store = new BriefingReportStore(props, renderer);
        assertThatThrownBy(() -> store.publish(header(0), List.of(), Map.of())).hasMessage("PDF_FONT_UNAVAILABLE");
        assertThat(directory).isEmptyDirectory();
    }

    @Test
    void rendersReproducibleSampleWithAiAndFallback() throws Exception {
        var props = properties("");
        var store = new BriefingReportStore(props, new BriefingPdfRenderer(props));
        var busan = article(26, "겨울 바다 산책과 해안 체험 안내", "https://example.org/busan");
        var jeju = article(50, "제주 겨울 산책 코스와 전시 소식", "https://example.org/jeju");
        var ai = new BriefingRegion(1, 26, "부산광역시", 1, BriefingRegion.Mode.AI, null,
                "부산의 겨울 바다 산책과 해안 체험 소식이 소개됐다. [1]");
        var fallback = new BriefingRegion(1, 50, "제주특별자치도", 1, BriefingRegion.Mode.FALLBACK, "NO_KEY",
                "[1] 제주 겨울 산책 코스와 전시 소식");
        var result = store.publish(header(2), List.of(ai, fallback), Map.of(26, List.of(busan), 50, List.of(jeju)));
        Path file = directory.resolve(result.name());
        try (var pdf = Loader.loadPDF(file.toFile())) {
            assertThat(new PDFTextStripper().getText(pdf)).contains("부산광역시", "제주특별자치도", "기사 제목 목록 (NO_KEY)");
            String export = System.getProperty("briefing.sample.output");
            if (export != null) {
                Path output = Path.of(export);
                Files.createDirectories(output.toAbsolutePath().getParent());
                Files.copy(file, output, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                var renderer = new PDFRenderer(pdf);
                for (int i = 0; i < pdf.getNumberOfPages(); i++) {
                    ImageIO.write(renderer.renderImageWithDPI(i, 130), "png",
                            Path.of("target", "briefing-sample-" + (i + 1) + ".png").toFile());
                }
            }
        }
    }

    private BriefingProperties properties(String fontPath) {
        return new BriefingProperties(directory, fontPath, Duration.ZERO);
    }

    private DailyBriefing header(int count) {
        return new DailyBriefing(1, CUTOFF.toLocalDate(), 2, CUTOFF, CUTOFF, 4, 0, count, count, null, null, null);
    }

    private BriefingArticle article(int region, String title, String link) {
        return new BriefingArticle(1, region, "지역", "hash", link, title, "예시 자료", "발췌",
                CUTOFF.minusHours(3), title, 1);
    }
}
