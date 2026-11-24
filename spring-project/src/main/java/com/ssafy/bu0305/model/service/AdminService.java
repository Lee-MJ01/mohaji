package com.ssafy.bu0305.model.service;

import org.springframework.web.multipart.MultipartFile;

import com.ssafy.bu0305.model.dto.AdminStats;
import com.ssafy.bu0305.model.dto.Attraction;

/** 관리자 기능 (통계 · 뉴스 수동 수집 · 관광지 관리는 이후 Step 에서 추가) */
public interface AdminService {

    AdminStats stats();

    /** 관광지 등록 → 새 번호 */
    int createAttraction(Attraction attraction);

    void updateAttraction(int no, Attraction attraction);

    /** 여행 계획에 담긴 관광지는 409 */
    void deleteAttraction(int no);

    /** 관광지 사진 업로드 → 웹 경로 */
    String uploadAttractionImage(MultipartFile file);
}
