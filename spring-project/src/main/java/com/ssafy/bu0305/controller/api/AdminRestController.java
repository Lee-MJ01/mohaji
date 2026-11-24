package com.ssafy.bu0305.controller.api;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import org.springframework.web.multipart.MultipartFile;

import com.ssafy.bu0305.model.dto.AdminStats;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.service.AdminService;
import com.ssafy.bu0305.model.service.NewsService;

import lombok.RequiredArgsConstructor;

/** 관리자 API : /api/admin/** 는 AdminInterceptor 가 관리자만 통과시킨다 */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminRestController {

    private final AdminService adminService;
    private final NewsService newsService;

    @GetMapping("/stats")
    public AdminStats stats() {
        return adminService.stats();
    }

    /** 뉴스 지금 수집 : 새로 저장한 기사 수. 수집 중이면 409 */
    @PostMapping("/news/crawl")
    public Map<String, Integer> crawl() {
        return Map.of("inserted", newsService.crawl());
    }

    // ---------- 관광지 등록·수정·삭제 (Usecase : 관광지 등록) ----------

    @PostMapping("/attractions")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Integer> createAttraction(@RequestBody Attraction attraction) {
        return Map.of("no", adminService.createAttraction(attraction));
    }

    @PutMapping("/attractions/{no:\\d+}")
    public Map<String, Integer> updateAttraction(@PathVariable int no, @RequestBody Attraction attraction) {
        adminService.updateAttraction(no, attraction);
        return Map.of("no", no);
    }

    @DeleteMapping("/attractions/{no:\\d+}")
    public Map<String, String> deleteAttraction(@PathVariable int no) {
        adminService.deleteAttraction(no);
        return Map.of("message", "삭제했어요.");
    }

    /** 관광지 사진 업로드 → { url } (폼에서 사진 주소 칸에 채운다) */
    @PostMapping(value = "/attractions/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, String> uploadImage(@RequestPart("image") MultipartFile image) {
        return Map.of("url", adminService.uploadAttractionImage(image));
    }
}
