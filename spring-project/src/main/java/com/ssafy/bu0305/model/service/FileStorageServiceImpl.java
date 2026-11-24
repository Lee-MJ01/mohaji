package com.ssafy.bu0305.model.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.ssafy.bu0305.config.EnjoyTripProperties;
import com.ssafy.bu0305.exception.ApiException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class FileStorageServiceImpl implements FileStorageService {

    private static final Set<String> EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp", "gif");
    private static final String WEB_PREFIX = "/uploads/";

    private final EnjoyTripProperties props;

    @Override
    public String saveImage(MultipartFile file, String category) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("사진을 골라 주세요.");
        }
        String ext = extensionOf(file.getOriginalFilename());
        String type = file.getContentType();
        if (!EXTENSIONS.contains(ext) || type == null || !type.startsWith("image/") || !hasImageSignature(file)) {
            throw ApiException.badRequest("이미지 파일만 올릴 수 있어요.");
        }

        LocalDate today = LocalDate.now();
        String relative = "%s/%d/%02d/%s.%s".formatted(category, today.getYear(), today.getMonthValue(),
                UUID.randomUUID(), ext);
        Path base = base();
        Path target = base.resolve(relative).normalize();
        if (!target.startsWith(base)) {
            throw ApiException.badRequest("이미지 파일만 올릴 수 있어요.");
        }
        try {
            Files.createDirectories(target.getParent());
            file.transferTo(target);
        } catch (IOException e) {
            log.error("사진 저장 실패", e);
            throw new IllegalStateException("사진을 저장하지 못했어요.", e);
        }
        return WEB_PREFIX + relative;
    }

    @Override
    public void delete(String webPath) {
        if (webPath == null || !webPath.startsWith(WEB_PREFIX)) {
            return; // /sample/ 같은 정적 샘플 경로는 건드리지 않는다
        }
        Path base = base();
        Path target = base.resolve(webPath.substring(WEB_PREFIX.length())).normalize();
        if (!target.startsWith(base)) {
            return;
        }
        try {
            Files.deleteIfExists(target);
        } catch (IOException e) {
            log.warn("사진 삭제 실패 : {}", webPath, e);
        }
    }

    private Path base() {
        return Path.of(props.upload().dir()).toAbsolutePath().normalize();
    }

    private String extensionOf(String name) {
        if (name == null || !name.contains(".")) {
            return "";
        }
        return name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    }

    /** 확장자·Content-Type 은 속이기 쉬우므로 파일 앞부분(매직 바이트)도 확인 */
    private boolean hasImageSignature(MultipartFile file) {
        byte[] h = new byte[12];
        int n;
        try (InputStream in = file.getInputStream()) {
            n = in.readNBytes(h, 0, h.length);
        } catch (IOException e) {
            return false;
        }
        if (n < 4) {
            return false;
        }
        boolean jpeg = (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF;
        boolean png = (h[0] & 0xFF) == 0x89 && h[1] == 0x50 && h[2] == 0x4E && h[3] == 0x47;
        boolean gif = h[0] == 0x47 && h[1] == 0x49 && h[2] == 0x46 && h[3] == 0x38;
        boolean webp = n >= 12 && h[0] == 0x52 && h[1] == 0x49 && h[2] == 0x46 && h[3] == 0x46
                && h[8] == 0x57 && h[9] == 0x45 && h[10] == 0x42 && h[11] == 0x50;
        return jpeg || png || gif || webp;
    }
}
