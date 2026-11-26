package com.ssafy.bu0305.model.service;

import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.PageResponse;
import com.ssafy.bu0305.model.dto.QnaAnswerForm;
import com.ssafy.bu0305.model.dto.QnaForm;
import com.ssafy.bu0305.model.dto.QnaQuestion;
import com.ssafy.bu0305.model.dto.QnaSearch;

public interface QnaService {

    /** 목록 : 비밀 질문은 본인·관리자 외에게 제목을 가린다 (login 은 null 가능) */
    PageResponse<QnaQuestion> list(QnaSearch cond, Member login);

    /** 상세 : 비밀 질문은 작성자·관리자만 (그 외 403). countHit 가 true 면 조회수 +1 */
    QnaQuestion get(int qnaId, Member login, boolean countHit);

    int write(Member login, QnaForm form);

    /** 작성자만, 답변이 달리기 전까지만 (이후 409) */
    void modify(Member login, int qnaId, QnaForm form);

    /** 작성자 또는 관리자 */
    void remove(Member login, int qnaId);

    int addAnswer(Member login, int qnaId, QnaAnswerForm form);

    void modifyAnswer(Member login, int answerId, QnaAnswerForm form);

    void removeAnswer(Member login, int answerId);
}
