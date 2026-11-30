package com.ssafy.bu0305.model.service;

import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.AdminAccount;
import com.ssafy.bu0305.model.dto.AdminAccountForm;
import com.ssafy.bu0305.model.dto.AdminContentRow;
import com.ssafy.bu0305.model.dto.AdminContentSearch;
import com.ssafy.bu0305.model.dto.AdminLog;
import com.ssafy.bu0305.model.dto.AdminStats;
import com.ssafy.bu0305.model.dto.Attraction;
import com.ssafy.bu0305.model.dto.Board;
import com.ssafy.bu0305.model.dto.Comment;
import com.ssafy.bu0305.model.dto.Hotplace;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.Notice;
import com.ssafy.bu0305.model.dto.PageResponse;
import com.ssafy.bu0305.model.dto.QnaAnswerForm;
import com.ssafy.bu0305.model.dto.QnaQuestion;
import com.ssafy.bu0305.model.mapper.AdminMapper;
import com.ssafy.bu0305.model.mapper.AttractionMapper;
import com.ssafy.bu0305.model.mapper.RegionMapper;
import com.ssafy.bu0305.util.SidoZcode;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminServiceImpl implements AdminService {

    private static final Set<Integer> TYPES = Set.of(12, 14, 15, 25, 28, 32, 38, 39);
    private static final Set<String> CONTENT_TYPES = Set.of("board", "comment", "hotplace", "qna");
    private static final int MAX_SIZE = 50;

    private final AdminMapper adminMapper;
    private final AttractionMapper attractionMapper;
    private final RegionMapper regionMapper;
    private final FileStorageService fileStorage;
    private final MemberService memberService;
    private final NoticeService noticeService;
    private final QnaService qnaService;
    private final BoardService boardService;
    private final HotplaceService hotplaceService;
    private final NewsService newsService;
    private final AdminLogService logService;

    // ======================= 인증·계정 =======================

    @Override
    public Member login(String userId, String userPw) {
        Member member = memberService.login(userId, userPw);
        return member != null && member.isAdmin() ? member : null;
    }

    @Override
    public List<AdminAccount> accounts() {
        return adminMapper.selectAdminAccounts();
    }

    @Override
    @Transactional
    public void createAccount(Member admin, AdminAccountForm form) {
        String email = form.email() == null ? "" : form.email().trim();
        int at = email.indexOf('@');
        if (at <= 0 || at != email.lastIndexOf('@') || at == email.length() - 1) {
            throw ApiException.badRequest("이메일을 올바르게 입력해 주세요.");
        }
        Member m = new Member();
        m.setUserId(form.userId());
        m.setUserName(form.userName());
        m.setEmailId(email.substring(0, at));
        m.setEmailDomain(email.substring(at + 1));
        m.setUserPw(form.tempPassword());
        memberService.createAdmin(m); // 검증·중복 확인·해시는 회원가입과 같다 (userId 는 trim 됨)
        logService.record(admin, AdminLogService.ACCOUNT_CREATE, "ACCOUNT", m.getUserId(),
                "관리자 계정 추가: " + m.getUserId());
    }

    @Override
    @Transactional
    public void changePassword(Member admin, String currentPw, String newPw) {
        memberService.changePassword(admin.getUserId(), currentPw, newPw);
        logService.record(admin, AdminLogService.PASSWORD_CHANGE, "ACCOUNT", admin.getUserId(), "비밀번호 변경");
    }

    // ======================= 대시보드 =======================

    @Override
    public AdminStats stats() {
        return adminMapper.selectStats();
    }

    @Override
    public List<AdminLog> logs(int limit) {
        return logService.recent(limit);
    }

    // ======================= 공지 =======================

    @Override
    @Transactional
    public int writeNotice(Member admin, Notice notice) {
        int id = noticeService.write(admin, notice);
        logService.record(admin, AdminLogService.NOTICE_CREATE, "NOTICE", id, "공지 등록: " + notice.getTitle());
        return id;
    }

    @Override
    @Transactional
    public void modifyNotice(Member admin, int noticeId, Notice notice) {
        noticeService.modify(admin, noticeId, notice);
        logService.record(admin, AdminLogService.NOTICE_UPDATE, "NOTICE", noticeId, "공지 수정: " + notice.getTitle());
    }

    @Override
    @Transactional
    public void removeNotice(Member admin, int noticeId) {
        Notice n = noticeService.get(noticeId);
        noticeService.remove(admin, noticeId);
        logService.record(admin, AdminLogService.NOTICE_DELETE, "NOTICE", noticeId, "공지 삭제: " + n.getTitle());
    }

    // ======================= QnA =======================

    @Override
    @Transactional
    public int addAnswer(Member admin, int qnaId, QnaAnswerForm form) {
        int id = qnaService.addAnswer(admin, qnaId, form);
        logService.record(admin, AdminLogService.ANSWER_CREATE, "ANSWER", id, "QnA #" + qnaId + " 답변 등록");
        return id;
    }

    @Override
    @Transactional
    public void modifyAnswer(Member admin, int answerId, QnaAnswerForm form) {
        qnaService.modifyAnswer(admin, answerId, form);
        logService.record(admin, AdminLogService.ANSWER_UPDATE, "ANSWER", answerId, "답변 #" + answerId + " 수정");
    }

    @Override
    @Transactional
    public void removeAnswer(Member admin, int answerId) {
        qnaService.removeAnswer(admin, answerId);
        logService.record(admin, AdminLogService.ANSWER_DELETE, "ANSWER", answerId, "답변 #" + answerId + " 삭제");
    }

    @Override
    @Transactional
    public void removeQna(Member admin, int qnaId) {
        QnaQuestion q = qnaService.removeByAdmin(qnaId);
        logService.record(admin, AdminLogService.QNA_DELETE, "QNA", qnaId, "QnA 삭제: " + q.getTitle());
    }

    // ======================= 콘텐츠 관리 =======================

    @Override
    public PageResponse<AdminContentRow> contents(AdminContentSearch cond) {
        if (cond.getType() == null || !CONTENT_TYPES.contains(cond.getType())) {
            throw ApiException.badRequest("목록 종류를 골라 주세요.");
        }
        cond.setPage(Math.max(cond.getPage(), 1));
        cond.setSize(Math.min(Math.max(cond.getSize(), 1), MAX_SIZE));
        String keyword = cond.getKeyword() == null ? "" : cond.getKeyword().trim();
        cond.setKeyword(keyword.isEmpty() ? null
                : keyword.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_"));

        int total = adminMapper.countContents(cond);
        List<AdminContentRow> items = total == 0 ? List.of() : adminMapper.selectContents(cond);
        return new PageResponse<>(items, total, cond.getPage(), cond.getSize());
    }

    @Override
    @Transactional
    public void removeBoard(Member admin, int boardId) {
        Board b = boardService.removeByAdmin(boardId);
        logService.record(admin, AdminLogService.BOARD_DELETE, "BOARD", boardId,
                "게시글 삭제: " + b.getTitle() + " (" + b.getUserId() + ")");
    }

    @Override
    @Transactional
    public void removeComment(Member admin, int commentId) {
        Comment c = boardService.removeCommentByAdmin(commentId);
        logService.record(admin, AdminLogService.COMMENT_DELETE, "COMMENT", commentId,
                "댓글 삭제: 게시글 #" + c.getBoardId() + " (" + c.getUserId() + ")");
    }

    @Override
    @Transactional
    public void removeHotplace(Member admin, int hotplaceId) {
        Hotplace h = hotplaceService.removeByAdmin(hotplaceId);
        logService.record(admin, AdminLogService.HOTPLACE_DELETE, "HOTPLACE", hotplaceId,
                "핫플 삭제: " + h.getTitle() + " (" + h.getUserId() + ")");
    }

    // ======================= 관광지 =======================

    @Override
    @Transactional
    public int createAttraction(Member admin, Attraction a) {
        validate(a);
        attractionMapper.insert(a);
        logService.record(admin, AdminLogService.ATTRACTION_CREATE, "ATTRACTION", a.getNo(),
                "관광지 등록: " + a.getTitle());
        return a.getNo();
    }

    @Override
    @Transactional
    public void updateAttraction(Member admin, int no, Attraction a) {
        if (attractionMapper.selectByNo(no) == null) {
            throw ApiException.notFound("해당 관광지를 찾을 수 없어요.");
        }
        validate(a);
        a.setNo(no);
        attractionMapper.update(a);
        logService.record(admin, AdminLogService.ATTRACTION_UPDATE, "ATTRACTION", no, "관광지 수정: " + a.getTitle());
    }

    @Override
    @Transactional
    public void deleteAttraction(Member admin, int no) {
        Attraction current = attractionMapper.selectByNo(no);
        if (current == null) {
            throw ApiException.notFound("해당 관광지를 찾을 수 없어요.");
        }
        if (attractionMapper.countPlanReferences(no) > 0) {
            throw ApiException.conflict("여행 계획에 담긴 관광지는 지울 수 없어요.");
        }
        attractionMapper.delete(no);
        logService.record(admin, AdminLogService.ATTRACTION_DELETE, "ATTRACTION", no,
                "관광지 삭제: " + current.getTitle());
    }

    @Override
    public String uploadAttractionImage(MultipartFile file) {
        return fileStorage.saveImage(file, "attractions");
    }

    // ======================= 뉴스 =======================

    /** 수집은 오래 걸릴 수 있어 트랜잭션 밖에서 돌리고, 기록 한 줄만 따로 남긴다 */
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public int crawlNews(Member admin) {
        int inserted = newsService.crawl();
        logService.record(admin, AdminLogService.NEWS_CRAWL, "NEWS", null, "뉴스 수집: 새 기사 " + inserted + "건");
        return inserted;
    }

    // ------------------------------------------------------------------

    /** 필수 : 이름·유형·시도·좌표. 열 길이는 attractions 테이블 정의에 맞춘다 */
    void validate(Attraction a) {
        String title = trim(a.getTitle());
        if (title == null || title.length() > 200) {
            throw ApiException.badRequest("관광지 이름은 1~200자로 입력해 주세요.");
        }
        a.setTitle(title);
        if (a.getContentTypeId() == null || !TYPES.contains(a.getContentTypeId())) {
            throw ApiException.badRequest("장소 유형을 골라 주세요.");
        }
        if (a.getAreaCode() == null || SidoZcode.of(a.getAreaCode()) == null) {
            throw ApiException.badRequest("시·도를 골라 주세요.");
        }
        if (a.getSiGunGuCode() != null && regionMapper.selectGuguns(a.getAreaCode()).stream()
                .noneMatch(g -> g.getGugunCode() == a.getSiGunGuCode())) {
            throw ApiException.badRequest("구·군이 시·도와 맞지 않아요.");
        }
        if (a.getLatitude() == null || a.getLongitude() == null) {
            throw ApiException.badRequest("지도에서 위치를 골라 주세요.");
        }
        if (a.getLatitude() < 33 || a.getLatitude() > 39 || a.getLongitude() < 124 || a.getLongitude() > 132) {
            throw ApiException.badRequest("대한민국 안의 위치를 골라 주세요.");
        }
        a.setFirstImage1(limit(trim(a.getFirstImage1()), 100, "사진 주소는 100자까지예요."));
        a.setFirstImage2(limit(trim(a.getFirstImage2()), 100, "사진 주소는 100자까지예요."));
        a.setTel(limit(trim(a.getTel()), 20, "전화번호는 20자까지예요."));
        a.setAddr1(limit(trim(a.getAddr1()), 100, "주소는 100자까지예요."));
        a.setAddr2(limit(trim(a.getAddr2()), 100, "상세 주소는 100자까지예요."));
        a.setHomepage(limit(trim(a.getHomepage()), 1000, "홈페이지 주소는 1000자까지예요."));
        a.setOverview(limit(trim(a.getOverview()), 10000, "소개는 10000자까지예요."));
    }

    private static String trim(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    private static String limit(String s, int max, String message) {
        if (s != null && s.length() > max) {
            throw ApiException.badRequest(message);
        }
        return s;
    }
}
