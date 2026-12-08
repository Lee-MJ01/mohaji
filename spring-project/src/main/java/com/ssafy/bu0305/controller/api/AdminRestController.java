package com.ssafy.bu0305.controller.api;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.ssafy.bu0305.auth.LoginAdmin;
import com.ssafy.bu0305.model.dto.AdminAccount;
import com.ssafy.bu0305.model.dto.AdminAccountForm;
import com.ssafy.bu0305.model.dto.AdminContentRow;
import com.ssafy.bu0305.model.dto.AdminContentSearch;
import com.ssafy.bu0305.model.dto.AdminLog;
import com.ssafy.bu0305.model.dto.AdminStats;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.Notice;
import com.ssafy.bu0305.model.dto.NoticeSearch;
import com.ssafy.bu0305.model.dto.PageResponse;
import com.ssafy.bu0305.model.dto.Plan;
import com.ssafy.bu0305.model.dto.QnaAnswerForm;
import com.ssafy.bu0305.model.dto.QnaQuestion;
import com.ssafy.bu0305.model.dto.QnaSearch;
import com.ssafy.bu0305.model.service.AdminService;
import com.ssafy.bu0305.model.service.NoticeService;
import com.ssafy.bu0305.model.service.PlanService;
import com.ssafy.bu0305.model.service.QnaService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;

/** 관리자 API : /api/admin/** 는 AdminInterceptor 가 관리자 세션(LOGIN_ADMIN)만 통과시킨다 (로그인 API 제외) */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminRestController {

    private final AdminService adminService;
    private final NoticeService noticeService;
    private final QnaService qnaService;
    private final PlanService planService;

    public record FeaturedRequest(@NotNull(message = "추천 여부를 골라 주세요.") Boolean featured, String note) {
    }

    @GetMapping("/plans")
    public PageResponse<Plan> plans(@RequestParam(defaultValue = "") String keyword,
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "10") int size) {
        return planService.adminPlans(keyword, page, size);
    }

    @PutMapping("/plans/{id:\\d+}/featured")
    public Map<String, String> setFeatured(@LoginAdmin Member admin, @PathVariable int id,
            @Valid @RequestBody FeaturedRequest req) {
        planService.setFeatured(admin, id, req.featured(), req.note());
        return Map.of("message", req.featured() ? "운영자 추천에 올렸어요." : "운영자 추천을 해제했어요.");
    }

    // ---------- 대시보드 ----------

    @GetMapping("/stats")
    public AdminStats stats() {
        return adminService.stats();
    }

    /** 최근 관리 기록 */
    @GetMapping("/logs")
    public List<AdminLog> logs(@RequestParam(defaultValue = "10") int limit) {
        return adminService.logs(limit);
    }

    // ---------- 공지 ----------

    @GetMapping("/notices")
    public PageResponse<Notice> notices(@ModelAttribute NoticeSearch cond) {
        return noticeService.list(cond);
    }

    @GetMapping("/notices/{id:\\d+}")
    public Notice notice(@PathVariable int id) {
        return noticeService.get(id); // 관리자 화면 조회는 조회수에 세지 않는다
    }

    @PostMapping("/notices")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Integer> writeNotice(@LoginAdmin Member admin, @Valid @RequestBody Notice notice) {
        return Map.of("id", adminService.writeNotice(admin, notice));
    }

    @PutMapping("/notices/{id:\\d+}")
    public Map<String, String> modifyNotice(@LoginAdmin Member admin, @PathVariable int id,
            @Valid @RequestBody Notice notice) {
        adminService.modifyNotice(admin, id, notice);
        return Map.of("message", "수정했어요.");
    }

    @DeleteMapping("/notices/{id:\\d+}")
    public Map<String, String> removeNotice(@LoginAdmin Member admin, @PathVariable int id) {
        adminService.removeNotice(admin, id);
        return Map.of("message", "삭제했어요.");
    }

    // ---------- QnA ----------

    /** answered=false 면 미답변만, true 면 답변 완료만, 없으면 전체(미답변이 먼저). 비밀글 제목도 보인다 */
    @GetMapping("/qna")
    public PageResponse<QnaQuestion> qnaList(@ModelAttribute QnaSearch cond,
            @RequestParam(required = false) Boolean answered) {
        if (answered != null) {
            cond.setStatus(answered ? "ANSWERED" : "WAITING");
        }
        return qnaService.adminList(cond);
    }

    /** 비밀글도 볼 수 있다 (조회수는 세지 않는다) */
    @GetMapping("/qna/{id:\\d+}")
    public QnaQuestion qna(@PathVariable int id) {
        return qnaService.adminGet(id);
    }

    @PostMapping("/qna/{id:\\d+}/answers")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Integer> addAnswer(@LoginAdmin Member admin, @PathVariable int id,
            @Valid @RequestBody QnaAnswerForm form) {
        return Map.of("answerId", adminService.addAnswer(admin, id, form));
    }

    @PutMapping("/qna/answers/{answerId:\\d+}")
    public Map<String, String> modifyAnswer(@LoginAdmin Member admin, @PathVariable int answerId,
            @Valid @RequestBody QnaAnswerForm form) {
        adminService.modifyAnswer(admin, answerId, form);
        return Map.of("message", "수정했어요.");
    }

    @DeleteMapping("/qna/answers/{answerId:\\d+}")
    public Map<String, String> removeAnswer(@LoginAdmin Member admin, @PathVariable int answerId) {
        adminService.removeAnswer(admin, answerId);
        return Map.of("message", "삭제했어요.");
    }

    @DeleteMapping("/qna/{id:\\d+}")
    public Map<String, String> removeQna(@LoginAdmin Member admin, @PathVariable int id) {
        adminService.removeQna(admin, id);
        return Map.of("message", "삭제했어요.");
    }

    // ---------- 콘텐츠 관리 ----------

    /** type = board | comment | hotplace | qna (그 외 400), keyword 는 제목(댓글은 내용)·작성자 검색 */
    @GetMapping("/contents")
    public PageResponse<AdminContentRow> contents(@ModelAttribute AdminContentSearch cond) {
        return adminService.contents(cond);
    }

    @DeleteMapping("/boards/{id:\\d+}")
    public Map<String, String> removeBoard(@LoginAdmin Member admin, @PathVariable int id) {
        adminService.removeBoard(admin, id);
        return Map.of("message", "삭제했어요.");
    }

    @DeleteMapping("/comments/{id:\\d+}")
    public Map<String, String> removeComment(@LoginAdmin Member admin, @PathVariable int id) {
        adminService.removeComment(admin, id);
        return Map.of("message", "삭제했어요.");
    }

    @DeleteMapping("/hotplaces/{id:\\d+}")
    public Map<String, String> removeHotplace(@LoginAdmin Member admin, @PathVariable int id) {
        adminService.removeHotplace(admin, id);
        return Map.of("message", "삭제했어요.");
    }

    // ---------- 관리자 계정 ----------

    @GetMapping("/accounts")
    public List<AdminAccount> accounts() {
        return adminService.accounts();
    }

    @PostMapping("/accounts")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, String> createAccount(@LoginAdmin Member admin, @Valid @RequestBody AdminAccountForm form) {
        adminService.createAccount(admin, form);
        return Map.of("message", "관리자 계정을 만들었어요.", "userId", form.userId().trim());
    }

    // ---------- 뉴스 ----------

    /** 뉴스 지금 수집 : 새로 저장한 기사 수. 수집 중이면 409 */
    @PostMapping("/news/crawl")
    public Map<String, Integer> crawl(@LoginAdmin Member admin) {
        return Map.of("inserted", adminService.crawlNews(admin));
    }

    // ---------- 관광지 등록·수정·삭제 (Usecase : 관광지 등록) ----------

    @PostMapping("/attractions")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Integer> createAttraction(@LoginAdmin Member admin, @RequestBody Attraction attraction) {
        return Map.of("no", adminService.createAttraction(admin, attraction));
    }

    @PutMapping("/attractions/{no:\\d+}")
    public Map<String, Integer> updateAttraction(@LoginAdmin Member admin, @PathVariable int no,
            @RequestBody Attraction attraction) {
        adminService.updateAttraction(admin, no, attraction);
        return Map.of("no", no);
    }

    @DeleteMapping("/attractions/{no:\\d+}")
    public Map<String, String> deleteAttraction(@LoginAdmin Member admin, @PathVariable int no) {
        adminService.deleteAttraction(admin, no);
        return Map.of("message", "삭제했어요.");
    }

    /** 관광지 사진 업로드 → { url } (폼에서 사진 주소 칸에 채운다) */
    @PostMapping(value = "/attractions/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, String> uploadImage(@RequestPart("image") MultipartFile image) {
        return Map.of("url", adminService.uploadAttractionImage(image));
    }
}
