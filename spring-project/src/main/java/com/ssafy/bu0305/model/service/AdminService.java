package com.ssafy.bu0305.model.service;

import java.util.List;

import org.springframework.web.multipart.MultipartFile;

import com.ssafy.bu0305.model.dto.AdminAccount;
import com.ssafy.bu0305.model.dto.AdminAccountForm;
import com.ssafy.bu0305.model.dto.AdminContentRow;
import com.ssafy.bu0305.model.dto.AdminContentSearch;
import com.ssafy.bu0305.model.dto.AdminLog;
import com.ssafy.bu0305.model.dto.AdminStats;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.Notice;
import com.ssafy.bu0305.model.dto.PageResponse;
import com.ssafy.bu0305.model.dto.QnaAnswerForm;

/**
 * 관리자 기능 (/api/admin/**). 쓰기 작업은 같은 트랜잭션에서 관리 기록(admin_logs)을 한 줄 남긴다.
 * 권한은 AdminInterceptor(LOGIN_ADMIN)가 확인하므로 여기서는 다시 묻지 않는다.
 */
public interface AdminService {

    // ---------- 인증·계정 ----------

    /** 관리자 로그인 : 아이디/비밀번호가 맞고 role=ADMIN 이면 회원 정보(비밀번호 제외), 아니면 null (USER 도 null) */
    Member login(String userId, String userPw);

    /** 관리자 계정 목록 */
    List<AdminAccount> accounts();

    /** 관리자 계정 추가 : 회원가입과 같은 검증. 아이디·이메일 중복 409 */
    void createAccount(Member admin, AdminAccountForm form);

    /** 내 비밀번호 변경 : 현재 비밀번호가 틀리면 400 */
    void changePassword(Member admin, String currentPw, String newPw);

    // ---------- 대시보드 ----------

    AdminStats stats();

    List<AdminLog> logs(int limit);

    // ---------- 공지 ----------

    int writeNotice(Member admin, Notice notice);

    void modifyNotice(Member admin, int noticeId, Notice notice);

    void removeNotice(Member admin, int noticeId);

    // ---------- QnA ----------

    int addAnswer(Member admin, int qnaId, QnaAnswerForm form);

    void modifyAnswer(Member admin, int answerId, QnaAnswerForm form);

    void removeAnswer(Member admin, int answerId);

    void removeQna(Member admin, int qnaId);

    // ---------- 콘텐츠 관리 ----------

    /** type 은 board/comment/hotplace/qna (그 외 400) */
    PageResponse<AdminContentRow> contents(AdminContentSearch cond);

    void removeBoard(Member admin, int boardId);

    void removeComment(Member admin, int commentId);

    void removeHotplace(Member admin, int hotplaceId);

    // ---------- 관광지 ----------

    /** 관광지 등록 → 새 번호 */
    int createAttraction(Member admin, Attraction attraction);

    void updateAttraction(Member admin, int no, Attraction attraction);

    /** 여행 계획에 담긴 관광지는 409 */
    void deleteAttraction(Member admin, int no);

    /** 관광지 사진 업로드 → 웹 경로 */
    String uploadAttractionImage(MultipartFile file);

    // ---------- 뉴스 ----------

    /** 지금 수집 → 새로 저장한 기사 수. 수집 중이면 409 */
    int crawlNews(Member admin);
}
