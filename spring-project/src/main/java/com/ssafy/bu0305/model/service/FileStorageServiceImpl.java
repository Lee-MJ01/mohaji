package com.ssafy.bu0305.model.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.ssafy.bu0305.config.EnjoyTripProperties;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.room.ReceiptPaths;
import com.ssafy.bu0305.util.ImageMetadataStripper;
import com.ssafy.bu0305.util.ImageMetadataStripper.Image;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class FileStorageServiceImpl implements FileStorageService {

    private static final String WEB_PREFIX = "/uploads/";

    private final EnjoyTripProperties props;

    @Override
    public String saveImage(MultipartFile file, String category) {
        if (!PUBLIC_CATEGORIES.contains(category)) {
            throw new IllegalArgumentException("공개 업로드 분류가 올바르지 않아요.");
        }
        LocalDate today = LocalDate.now();
        return store(file, "%s/%d/%02d".formatted(category, today.getYear(), today.getMonthValue())).webPath();
    }

    @Override
    public StoredImage saveReceipt(MultipartFile file, String roomId) {
        if (!ReceiptPaths.validRoomId(roomId)) {
            throw ApiException.notFound("여행방을 찾을 수 없어요.");
        }
        return store(file, "receipts/" + roomId);
    }

    private StoredImage store(MultipartFile file, String folder) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("사진을 골라 주세요.");
        }
        String ext = extensionOf(file.getOriginalFilename());
        Image image;
        try {
            String type = file.getContentType();
            if (type == null || !type.startsWith("image/") || !Set.of("jpg", "jpeg", "png", "gif", "webp").contains(ext)) {
                throw ApiException.badRequest("이미지 파일만 올릴 수 있어요.");
            }
            image = ImageMetadataStripper.strip(file.getBytes(), ext);
        } catch (IOException e) {
            throw ApiException.badRequest("사진을 읽지 못했어요. 다른 사진으로 해 주세요.");
        }
        String relative = folder + "/" + UUID.randomUUID() + "." + ext;
        Path base = base();
        Path parent = base.resolve(folder);
        try {
            Files.createDirectories(parent);
            if (!parent.toRealPath().equals(base.toRealPath().resolve(folder))) {
                throw new IOException("업로드 폴더가 올바르지 않아요.");
            }
            Files.write(base.resolve(relative), image.bytes(), StandardOpenOption.CREATE_NEW);
        } catch (IOException e) {
            log.warn("사진 저장 실패: {}", e.getClass().getSimpleName());
            throw new IllegalStateException("사진을 저장하지 못했어요.", e);
        }
        return new StoredImage(WEB_PREFIX + relative, image);
    }

    @Override
    public Optional<Image> readReceipt(String webPath) {
        Optional<Path> target = receiptFile(webPath);
        if (target.isEmpty()) {
            return Optional.empty();
        }
        try {
            String extension = extensionOf(webPath);
            // 예전 공개 폴더에 저장된 파일도 전달 전에 메타데이터를 제거한다.
            if (ReceiptPaths.legacy(webPath)) {
                return Optional.of(ImageMetadataStripper.strip(Files.readAllBytes(target.get()), extension));
            }
            MediaType type = switch (extension) {
                case "jpg", "jpeg" -> MediaType.IMAGE_JPEG;
                case "png" -> MediaType.IMAGE_PNG;
                case "gif" -> MediaType.IMAGE_GIF;
                case "webp" -> new MediaType("image", "webp");
                default -> throw new IllegalArgumentException();
            };
            return Optional.of(new Image(Files.readAllBytes(target.get()), type));
        } catch (IOException | ApiException e) {
            return Optional.empty();
        }
    }

    @Override
    public boolean receiptExists(String webPath) {
        return receiptFile(webPath).isPresent();
    }

    private Optional<Path> receiptFile(String webPath) {
        return ReceiptPaths.valid(webPath) ? existingFile(webPath) : Optional.empty();
    }

    @Override
    public List<String> listRoomReceipts(String roomId) {
        if (!ReceiptPaths.validRoomId(roomId)) {
            return List.of();
        }
        Path base = base();
        Path folder = base.resolve("receipts").resolve(roomId);
        try {
            if (!Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS)
                    || !folder.toRealPath().equals(base.toRealPath().resolve("receipts").resolve(roomId))) {
                return List.of();
            }
            try (var files = Files.list(folder)) {
                String prefix = ReceiptPaths.PREFIX + roomId + "/";
                return files.filter(file -> Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS))
                        .map(file -> prefix + file.getFileName())
                        .filter(path -> ReceiptPaths.inRoom(path, roomId))
                        .toList();
            }
        } catch (IOException e) {
            log.warn("방 영수증 파일 목록 조회 실패: {}", e.getClass().getSimpleName());
            return List.of();
        }
    }

    @Override
    public void delete(String webPath) {
        existingFile(webPath).ifPresent(target -> {
            try {
                Files.deleteIfExists(target);
            } catch (IOException e) {
                log.warn("사진 삭제 실패: {}", e.getClass().getSimpleName());
            }
        });
    }

    private Optional<Path> existingFile(String webPath) {
        if (webPath == null || !webPath.startsWith(WEB_PREFIX) || webPath.contains("\\")
                || webPath.contains("..") || webPath.indexOf(':') >= 0 || webPath.indexOf(0) >= 0) {
            return Optional.empty();
        }
        Path base = base();
        try {
            Path relative = Path.of(webPath.substring(WEB_PREFIX.length()));
            Path target = base.resolve(relative).normalize();
            if (target.startsWith(base) && Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)
                    && target.toRealPath().equals(base.toRealPath().resolve(relative))) {
                return Optional.of(target);
            }
        } catch (IOException | InvalidPathException e) {
            return Optional.empty();
        }
        return Optional.empty();
    }

    private Path base() {
        return Path.of(props.upload().dir()).toAbsolutePath().normalize();
    }

    private static String extensionOf(String name) {
        if (name == null || !name.contains(".")) {
            return "";
        }
        return name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    }
}
