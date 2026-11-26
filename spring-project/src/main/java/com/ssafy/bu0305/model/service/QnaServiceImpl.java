package com.ssafy.bu0305.model.service;

import java.util.List;

import org.springframework.stereotype.Service;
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

import lombok.RequiredArgsConstructor;

/** QnA 게시판 (F115) : 비밀글·권한·수정 가능 여부는 모두 여기서 판단한다 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class QnaServiceImpl implements QnaService {

    private static final int MAX_SIZE = 50;
    static final String SECRET_TITLE = "비밀 질문이에요";

    private final QnaMapper qnaMapper;

    @Override
    public PageResponse<QnaQuestion> list(QnaSearch cond, Member login) {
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

        int total = qnaMapper.count(cond);
        List<QnaQuestion> items = total == 0 ? List.of() : qnaMapper.search(cond);
        // 비밀 질문 제목 가림 (본문은 목록 쿼리에서 아예 가져오지 않는다)
        items.forEach(q -> {
            if (Boolean.TRUE.equals(q.getIsSecret()) && !canRead(q, login)) {
                q.setTitle(SECRET_TITLE);
            }
        });
        return new PageResponse<>(items, total, cond.getPage(), cond.getSize());
    }

    @Override
    @Transactional
    public QnaQuestion get(int qnaId, Member login, boolean countHit) {
        QnaQuestion q = find(qnaId);
        if (Boolean.TRUE.equals(q.getIsSecret()) && !canRead(q, login)) {
            throw ApiException.forbidden("비밀 질문은 작성자와 관리자만 볼 수 있어요.");
        }
        if (countHit) {
            qnaMapper.increaseHit(qnaId);
            q.setHit(q.getHit() + 1);
        }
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
        if (!q.getUserId().equals(login.getUserId()) && !login.isAdmin()) {
            throw ApiException.forbidden("작성자 또는 관리자만 할 수 있어요.");
        }
        qnaMapper.delete(qnaId); // 답변은 ON DELETE CASCADE
    }

    @Override
    @Transactional
    public int addAnswer(Member login, int qnaId, QnaAnswerForm form) {
        requireAdmin(login);
        find(qnaId);
        QnaAnswer a = new QnaAnswer();
        a.setQnaId(qnaId);
        a.setUserId(login.getUserId());
        a.setContent(form.content().trim());
        qnaMapper.insertAnswer(a);
        return a.getAnswerId();
    }

    @Override
    @Transactional
    public void modifyAnswer(Member login, int answerId, QnaAnswerForm form) {
        requireAdmin(login);
        QnaAnswer a = findAnswer(answerId);
        a.setContent(form.content().trim());
        qnaMapper.updateAnswer(a);
    }

    @Override
    @Transactional
    public void removeAnswer(Member login, int answerId) {
        requireAdmin(login);
        findAnswer(answerId);
        qnaMapper.deleteAnswer(answerId);
    }

    // ------------------------------------------------------------------

    private boolean canRead(QnaQuestion q, Member login) {
        return login != null && (login.isAdmin() || q.getUserId().equals(login.getUserId()));
    }

    private void requireAdmin(Member login) {
        if (!login.isAdmin()) {
            throw ApiException.forbidden("관리자만 답변할 수 있어요.");
        }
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
