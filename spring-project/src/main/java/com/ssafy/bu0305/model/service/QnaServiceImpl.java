package com.ssafy.bu0305.model.service;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.PageResponse;
import com.ssafy.bu0305.model.dto.QnaAnswer;
import com.ssafy.bu0305.model.dto.QnaAnswerForm;
import com.ssafy.bu0305.model.dto.QnaForm;
import com.ssafy.bu0305.model.dto.QnaQuestion;
import com.ssafy.bu0305.model.dto.QnaSearch;
import com.ssafy.bu0305.model.mapper.QnaMapper;
import com.ssafy.bu0305.notification.NotificationService;

import lombok.RequiredArgsConstructor;

/** QnA 게시판 (F115) : 비밀글·권한·수정 가능 여부는 모두 여기서 판단한다 */
@Service
@RequiredArgsConstructor
// 조회는 트랜잭션을 열지 않는다 : DB 가 멀면 시작·종료 왕복이 조회보다 오래 걸린다
@Transactional(propagation = Propagation.SUPPORTS, readOnly = true)
public class QnaServiceImpl implements QnaService {

    private static final int MAX_SIZE = 50;
    static final String SECRET_TITLE = "비밀 질문이에요";

    private final QnaMapper qnaMapper;
    private NotificationService notifications;

    @Autowired(required = false)
    void setNotificationService(NotificationService notifications) {
        this.notifications = notifications;
    }

    @Override
    public PageResponse<QnaQuestion> list(QnaSearch cond, Member login) {
        normalize(cond);
        cond.setAdmin(false);
        cond.setViewerId(login == null ? null : login.getUserId());
        int total = qnaMapper.count(cond);
        List<QnaQuestion> items = total == 0 ? List.of() : qnaMapper.search(cond);
        // 비밀 질문 제목 가림 (본문은 목록 쿼리에서 아예 가져오지 않는다)
        items.forEach(q -> {
            if (Boolean.TRUE.equals(q.getIsSecret()) && !canRead(q, login)) {
                q.setTitle(SECRET_TITLE);
                q.setUserName("비공개");
            }
        });
        return new PageResponse<>(items, total, cond.getPage(), cond.getSize());
    }

    /** 관리자 목록 : 비밀 질문도 제목을 가리지 않는다. sort 가 latest 면 미답변이 먼저 */
    @Override
    public PageResponse<QnaQuestion> adminList(QnaSearch cond) {
        normalize(cond);
        cond.setAdmin(true);
        cond.setViewerId(null);
        if (!"views".equals(cond.getSort())) {
            cond.setSort("admin");
        }
        int total = qnaMapper.count(cond);
        List<QnaQuestion> items = total == 0 ? List.of() : qnaMapper.search(cond);
        return new PageResponse<>(items, total, cond.getPage(), cond.getSize());
    }

    private void normalize(QnaSearch cond) {
        cond.setPage(Math.max(cond.getPage(), 1));
        cond.setSize(Math.min(Math.max(cond.getSize(), 1), MAX_SIZE));
        if (cond.getKey() == null) {
            cond.setKey("title");
        }
        if (!"WAITING".equals(cond.getStatus()) && !"ANSWERED".equals(cond.getStatus())) {
            cond.setStatus(null);
        }
        String word = cond.getWord() == null ? "" : cond.getWord().trim();
        cond.setWord(word.isEmpty() ? null
                : word.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_"));
    }

    @Override
    @Transactional
    public QnaQuestion get(int qnaId, Member login) {
        QnaQuestion q = find(qnaId);
        if (Boolean.TRUE.equals(q.getIsSecret()) && !canRead(q, login)) {
            throw ApiException.forbidden("비밀 질문은 작성자만 볼 수 있어요.");
        }
        q.setAnswers(qnaMapper.findAnswers(qnaId));
        return q;
    }

    /** 관리자 상세 : 비밀 질문도 볼 수 있다 */
    @Override
    public QnaQuestion adminGet(int qnaId) {
        QnaQuestion q = find(qnaId);
        q.setAnswers(qnaMapper.findAnswers(qnaId));
        return q;
    }

    @Override
    @Transactional
    public int write(Member login, QnaForm form) {
        QnaQuestion q = new QnaQuestion();
        q.setUserId(login.getUserId());
        q.setTitle(form.title().trim());
        q.setContent(form.content().trim());
        q.setIsSecret(Boolean.TRUE.equals(form.secret()));
        qnaMapper.insert(q);
        return q.getQnaId();
    }

    @Override
    @Transactional
    public void modify(Member login, int qnaId, QnaForm form) {
        QnaQuestion q = find(qnaId);
        if (!q.getUserId().equals(login.getUserId())) {
            throw ApiException.forbidden("작성자만 할 수 있어요.");
        }
        if (q.getAnswerCount() > 0) {
            throw ApiException.conflict("답변이 달린 질문은 수정할 수 없어요.");
        }
        q.setTitle(form.title().trim());
        q.setContent(form.content().trim());
        q.setIsSecret(Boolean.TRUE.equals(form.secret()));
        qnaMapper.update(q);
    }

    @Override
    @Transactional
    public void remove(Member login, int qnaId) {
        QnaQuestion q = find(qnaId);
        if (!q.getUserId().equals(login.getUserId())) {
            throw ApiException.forbidden("작성자만 할 수 있어요.");
        }
        qnaMapper.delete(qnaId); // 답변은 ON DELETE CASCADE
    }

    @Override
    @Transactional
    public QnaQuestion removeByAdmin(int qnaId) {
        QnaQuestion q = find(qnaId);
        qnaMapper.delete(qnaId); // 답변은 ON DELETE CASCADE
        return q;
    }

    @Override
    @Transactional
    public int addAnswer(Member login, int qnaId, QnaAnswerForm form) {
        QnaQuestion q = find(qnaId);
        QnaAnswer a = new QnaAnswer();
        a.setQnaId(qnaId);
        a.setUserId(login.getUserId());
        a.setContent(form.content().trim());
        qnaMapper.insertAnswer(a);
        if (notifications != null && q != null) {
            notifications.notify(q.getUserId(), "QNA_ANSWER", "질문에 답변이 달렸어요",
                    "'" + q.getTitle() + "' 질문에 답변이 등록됐어요.",
                    "/qna/" + qnaId, login.getUserId());
        }
        return a.getAnswerId();
    }

    @Override
    @Transactional
    public void modifyAnswer(Member login, int answerId, QnaAnswerForm form) {
        QnaAnswer a = findAnswer(answerId);
        a.setContent(form.content().trim());
        qnaMapper.updateAnswer(a);
    }

    @Override
    @Transactional
    public void removeAnswer(Member login, int answerId) {
        findAnswer(answerId);
        qnaMapper.deleteAnswer(answerId);
    }

    // ------------------------------------------------------------------

    private boolean canRead(QnaQuestion q, Member login) {
        return login != null && q.getUserId().equals(login.getUserId());
    }

    private QnaQuestion find(int qnaId) {
        QnaQuestion q = qnaMapper.findById(qnaId);
        if (q == null) {
            throw ApiException.notFound("질문을 찾을 수 없어요.");
        }
        return q;
    }

    private QnaAnswer findAnswer(int answerId) {
        QnaAnswer a = qnaMapper.findAnswerById(answerId);
        if (a == null) {
            throw ApiException.notFound("답변을 찾을 수 없어요.");
        }
        return a;
    }
}
