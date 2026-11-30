package com.ssafy.bu0305.model.service;

import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.PageResponse;
import com.ssafy.bu0305.model.dto.QnaAnswerForm;
import com.ssafy.bu0305.model.dto.QnaForm;
import com.ssafy.bu0305.model.dto.QnaQuestion;
import com.ssafy.bu0305.model.dto.QnaSearch;

public interface QnaService {

    /** 목록 : 비밀 질문은 작성자 외에게 제목을 가린다 (login 은 null 가능) */
    PageResponse<QnaQuestion> list(QnaSearch cond, Member login);

    /** 상세 : 비밀 질문은 작성자만 (그 외 403). 조회수는 ViewCountService 가 센다 */
    QnaQuestion get(int qnaId, Member login);

    int write(Member login, QnaForm form);

    /** 작성자만, 답변이 달리기 전까지만 (이후 409) */
    void modify(Member login, int qnaId, QnaForm form);

    /** 작성자만 */
    void remove(Member login, int qnaId);

    // ---------- 관리자 API(/api/admin/qna/**) 전용 : 권한은 AdminInterceptor 가 확인한다 ----------

    /** 관리자 목록 : 비밀글 제목도 보이고, 기본 정렬은 미답변이 먼저 */
    PageResponse<QnaQuestion> adminList(QnaSearch cond);

    /** 관리자 상세 : 비밀글도 볼 수 있다 */
    QnaQuestion adminGet(int qnaId);

    /** 관리자 삭제 (소유자 검사 없음) : 지운 질문을 돌려준다. 없으면 404 */
    QnaQuestion removeByAdmin(int qnaId);

    /** admin 은 답변 작성자(user_id)로 저장된다 */
    int addAnswer(Member admin, int qnaId, QnaAnswerForm form);

    void modifyAnswer(Member admin, int answerId, QnaAnswerForm form);

    void removeAnswer(Member admin, int answerId);
}
