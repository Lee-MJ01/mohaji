package com.ssafy.bu0305.model.service;

import org.springframework.web.multipart.MultipartFile;

/** 업로드 이미지 저장·삭제 (프로젝트 밖 폴더, /uploads/** 로 노출) */
public interface FileStorageService {

    /** 이미지 저장 → 웹 경로(/uploads/hotplaces/2026/11/uuid.jpg) 반환 */
    String saveImage(MultipartFile file, String category);

    /** 웹 경로로 파일 삭제 (없거나 /uploads/ 경로가 아니면 무시) */
    void delete(String webPath);
}
