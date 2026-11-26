package com.ssafy.bu0305.model.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.PageResponse;
import com.ssafy.bu0305.model.dto.QnaAnswer;
import com.ssafy.bu0305.model.dto.QnaAnswerForm;
import com.ssafy.bu0305.model.dto.QnaForm;
import com.ssafy.bu0305.model.dto.QnaQuestion;
import com.ssafy.bu0305.model.dto.QnaSearch;
import com.ssafy.bu0305.model.mapper.QnaMapper;

@ExtendWith(MockitoExtension.class)
class QnaServiceImplTest {

    @Mock
    QnaMapper qnaMapper;
    @InjectMocks
    QnaServiceImpl service;

    private Member member(String id, String role) {
        Member m = new Member();
        m.setUserId(id);
        m.setRole(role);
        return m;
    }

    private QnaQuestion question(int id, String owner, boolean secret, int answers) {
        QnaQuestion q = new QnaQuestion();
        q.setQnaId(id);
        q.setUserId(owner);
        q.setTitle("제목");
        q.setContent("내용");
        q.setIsSecret(secret);
        q.setAnswerCount(answers);
        q.setStatus(answers > 0 ? "ANSWERED" : "WAITING");
        return q;
    }

    private QnaForm form() {
        return new QnaForm("새 제목", "새 내용", false);
    }

    @Test
    void 비밀글은_타인에게_목록_제목을_가린다() {
        when(qnaMapper.count(any())).thenReturn(2);
        when(qnaMapper.search(any())).thenReturn(List.of(
                question(1, "writer", true, 0), question(2, "writer", false, 0)));

        PageResponse<QnaQuestion> r = service.list(new QnaSearch(), member("other", "USER"));

        assertEquals("비밀 질문이에요", r.getItems().get(0).getTitle());
        assertEquals("제목", r.getItems().get(1).getTitle());
    }

    @Test
    void 비밀글은_작성자와_관리자에게는_제목이_보인다() {
        when(qnaMapper.count(any())).thenReturn(1);
        when(qnaMapper.search(any())).thenAnswer(i -> List.of(question(1, "writer", true, 0)));

        assertEquals("제목", service.list(new QnaSearch(), member("writer", "USER")).getItems().get(0).getTitle());
        assertEquals("제목", service.list(new QnaSearch(), member("admin", "ADMIN")).getItems().get(0).getTitle());
    }

    @Test
    void 비밀글_상세는_타인에게_403() {
        when(qnaMapper.findById(1)).thenReturn(question(1, "writer", true, 0));

        ApiException e = assertThrows(ApiException.class, () -> service.get(1, member("other", "USER"), true));
        assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
        verify(qnaMapper, never()).increaseHit(1);
    }

    @Test
    void 비로그인도_비밀글_상세는_403() {
        when(qnaMapper.findById(1)).thenReturn(question(1, "writer", true, 0));

        ApiException e = assertThrows(ApiException.class, () -> service.get(1, null, false));
        assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
    }

    @Test
    void 관리자는_비밀글_상세를_볼_수_있다() {
        when(qnaMapper.findById(1)).thenReturn(question(1, "writer", true, 0));
        when(qnaMapper.findAnswers(1)).thenReturn(List.of());

        QnaQuestion q = service.get(1, member("admin", "ADMIN"), true);

        assertEquals("제목", q.getTitle());
        verify(qnaMapper).increaseHit(1);
    }

    @Test
    void 공개글은_비로그인도_볼_수_있다() {
        when(qnaMapper.findById(1)).thenReturn(question(1, "writer", false, 0));
        when(qnaMapper.findAnswers(1)).thenReturn(List.of());

        assertEquals("제목", service.get(1, null, false).getTitle());
    }

    @Test
    void 답변이_달린_질문을_수정하면_409() {
        when(qnaMapper.findById(1)).thenReturn(question(1, "writer", false, 1));

        ApiException e = assertThrows(ApiException.class, () -> service.modify(member("writer", "USER"), 1, form()));
        assertEquals(HttpStatus.CONFLICT, e.getStatus());
        assertEquals("답변이 달린 질문은 수정할 수 없어요.", e.getMessage());
        verify(qnaMapper, never()).update(any());
    }

    @Test
    void 작성자가_아니면_수정_403() {
        when(qnaMapper.findById(1)).thenReturn(question(1, "writer", false, 0));

        ApiException e = assertThrows(ApiException.class, () -> service.modify(member("other", "USER"), 1, form()));
        assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
    }

    @Test
    void 작성자는_답변_전에_수정할_수_있다() {
        when(qnaMapper.findById(1)).thenReturn(question(1, "writer", false, 0));

        service.modify(member("writer", "USER"), 1, form());

        verify(qnaMapper).update(any());
    }

    @Test
    void 일반_회원이_답변하면_403() {
        ApiException e = assertThrows(ApiException.class,
                () -> service.addAnswer(member("writer", "USER"), 1, new QnaAnswerForm("답변")));
        assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
        verify(qnaMapper, never()).insertAnswer(any());
    }

    @Test
    void 관리자는_답변을_등록할_수_있다() {
        when(qnaMapper.findById(1)).thenReturn(question(1, "writer", false, 0));
        // useGeneratedKeys 를 흉내 낸다
        when(qnaMapper.insertAnswer(any())).thenAnswer(i -> {
            i.<QnaAnswer>getArgument(0).setAnswerId(7);
            return 1;
        });

        int id = service.addAnswer(member("admin", "ADMIN"), 1, new QnaAnswerForm("  답변  "));

        assertEquals(7, id);
        verify(qnaMapper).insertAnswer(any());
    }

    @Test
    void 작성자가_아닌_회원의_삭제는_403() {
        when(qnaMapper.findById(1)).thenReturn(question(1, "writer", false, 0));

        ApiException e = assertThrows(ApiException.class, () -> service.remove(member("other", "USER"), 1));
        assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
        verify(qnaMapper, never()).delete(1);
    }

    @Test
    void 관리자는_삭제할_수_있다() {
        when(qnaMapper.findById(1)).thenReturn(question(1, "writer", false, 0));

        service.remove(member("admin", "ADMIN"), 1);

        verify(qnaMapper).delete(1);
    }

    @Test
    void 없는_질문은_404() {
        when(qnaMapper.findById(9)).thenReturn(null);

        ApiException e = assertThrows(ApiException.class, () -> service.get(9, null, false));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatus());
    }

    @Test
    void 잘못된_상태_값은_무시한다() {
        QnaSearch cond = new QnaSearch();
        cond.setStatus("HACK");
        when(qnaMapper.count(any())).thenReturn(0);

        service.list(cond, null);

        assertNull(cond.getStatus());
    }
}
