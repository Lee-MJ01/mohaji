package com.ssafy.bu0305.batch.pdf;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

import org.apache.pdfbox.Loader;
import org.springframework.stereotype.Component;

import com.ssafy.bu0305.batch.config.BriefingProperties;
import com.ssafy.bu0305.batch.domain.BriefingArticle;
import com.ssafy.bu0305.batch.domain.BriefingRegion;
import com.ssafy.bu0305.batch.domain.DailyBriefing;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class BriefingReportStore {

    private final BriefingProperties properties;
    private final BriefingPdfRenderer renderer;

    public record Published(String name, String sha256) { }

    public Published publish(DailyBriefing header, List<BriefingRegion> regions,
                             Map<Integer, List<BriefingArticle>> articles) throws IOException {
        String name = fileName(header.reportDate());
        Path root = Files.createDirectories(properties.reportDir()).toRealPath();
        Path temporary = Files.createTempFile(root, "briefing-", ".tmp");
        try {
            try (var out = Files.newOutputStream(temporary)) {
                renderer.render(header, regions, articles, out);
            }
            try (var pdf = Loader.loadPDF(temporary.toFile())) {
                if (pdf.getNumberOfPages() == 0) {
                    throw new IOException("PDF_EMPTY");
                }
            }
            String hash;
            try (var stream = Files.newInputStream(temporary)) {
                hash = digest(stream);
            }
            Files.move(temporary, root.resolve(name), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            return new Published(name, hash);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    public boolean available(LocalDate date, String name, String hash) {
        if (name == null || hash == null) {
            return false;
        }
        try {
            safeFile(date, name);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    public boolean matches(DailyBriefing header) throws IOException {
        if (header.pdfName() == null || header.pdfSha256() == null) {
            return false;
        }
        try (var stream = open(header.reportDate(), header.pdfName())) {
            return header.pdfSha256().equals(digest(stream));
        } catch (NoSuchFileException e) {
            return false;
        }
    }

    public byte[] download(LocalDate date, String name, String hash) throws IOException {
        try (var stream = open(date, name)) {
            byte[] content = stream.readAllBytes();
            if (!digest(new java.io.ByteArrayInputStream(content)).equals(hash)) {
                throw new IOException("PDF_HASH_MISMATCH");
            }
            return content;
        }
    }

    public static String fileName(LocalDate date) {
        return "briefing-" + date + ".pdf";
    }

    private InputStream open(LocalDate date, String name) throws IOException {
        return Files.newInputStream(safeFile(date, name), LinkOption.NOFOLLOW_LINKS);
    }

    private Path safeFile(LocalDate date, String name) throws IOException {
        if (!fileName(date).equals(name)) {
            throw new IOException("PDF_PATH_MISMATCH");
        }
        Path root = properties.reportDir().toRealPath();
        Path path = root.resolve(name);
        var attrs = Files.readAttributes(path, java.nio.file.attribute.BasicFileAttributes.class,
                LinkOption.NOFOLLOW_LINKS);
        if (!attrs.isRegularFile() || !path.toRealPath().getParent().equals(root)) {
            throw new IOException("PDF_PATH_MISMATCH");
        }
        return path;
    }

    private static String digest(InputStream stream) throws IOException {
        try {
            var hash = java.security.MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[8192];
            for (int read; (read = stream.read(buffer)) != -1;) {
                hash.update(buffer, 0, read);
            }
            return HexFormat.of().formatHex(hash.digest());
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
