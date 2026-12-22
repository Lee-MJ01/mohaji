package com.ssafy.bu0305.model.service;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.web.multipart.MultipartFile;

import com.ssafy.bu0305.util.ImageMetadataStripper.Image;

/** 업로드 이미지 저장·삭제. 공개 사진만 정적 리소스로 제공한다. */
public interface FileStorageService {

    Set<String> PUBLIC_CATEGORIES = Set.of("attractions", "hotplaces");

    StoredImage saveReceipt(MultipartFile file, String roomId);

    Optional<Image> readReceipt(String webPath);

    boolean receiptExists(String webPath);

    List<String> listRoomReceipts(String roomId);

    record StoredImage(String webPath, Image image) {
    }

    /** 이미지 저장 → 웹 경로(/uploads/hotplaces/2026/11/uuid.jpg) 반환 */
    String saveImage(MultipartFile file, String category);

    /** 웹 경로로 파일 삭제 (없거나 /uploads/ 경로가 아니면 무시) */
    void delete(String webPath);
}
