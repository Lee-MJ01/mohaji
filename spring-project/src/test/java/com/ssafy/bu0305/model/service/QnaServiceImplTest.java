package com.ssafy.bu0305.model.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
    void 비밀글은_작성자에게만_제목이_보인다_사용자_API에서는_관리자도_가린다() {
        when(qnaMapper.count(any())).thenReturn(1);
        when(qnaMapper.search(any())).thenAnswer(i -> List.of(question(1, "writer", true, 0)));

        assertEquals("제목", service.list(new QnaSearch(), member("writer", "USER")).getItems().get(0).getTitle());
        assertEquals("비밀 질문이에요", service.list(new QnaSearch(), member("admin", "ADMIN")).getItems().get(0).getTitle());
    }

    @Test
    void 관리자_목록은_비밀글_제목도_보이고_미답변이_먼저_정렬된다() {
        when(qnaMapper.count(any())).thenReturn(1);
        when(qnaMapper.search(any())).thenAnswer(i -> List.of(question(1, "writer", true, 0)));
        QnaSearch cond = new QnaSearch();

        PageResponse<QnaQuestion> r = service.adminList(cond);

        assertEquals("제목", r.getItems().get(0).getTitle());
        assertEquals("admin", cond.getSort());
    }

    @Test
    void 비밀글_상세는_타인에게_403() {
        when(qnaMapper.findById(1)).thenReturn(question(1, "writer", true, 0));

        ApiException e = assertThrows(ApiException.class, () -> service.get(1, member("other", "USER")));
        assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
    }

    @Test
    void 비로그인도_비밀글_상세는_403() {
        when(qnaMapper.findById(1)).thenReturn(question(1, "writer", true, 0));

        ApiException e = assertThrows(ApiException.class, () -> service.get(1, null));
        assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
    }

    @Test
    void 사용자_API에서는_관리자도_비밀글_상세가_403() {
        when(qnaMapper.findById(1)).thenReturn(question(1, "writer", true, 0));

        ApiException e = assertThrows(ApiException.class, () -> service.get(1, member("admin", "ADMIN")));
        assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
    }

    @Test
    void 관리자_상세는_비밀글도_볼_수_있다() {
        when(qnaMapper.findById(1)).thenReturn(question(1, "writer", true, 0));
        when(qnaMapper.findAnswers(1)).thenReturn(List.of());

        QnaQuestion q = service.adminGet(1);

        assertEquals("제목", q.getTitle());
    }

    @Test
    void 공개글은_비로그인도_볼_수_있다() {
        when(qnaMapper.findById(1)).thenReturn(question(1, "writer", false, 0));
        when(qnaMapper.findAnswers(1)).thenReturn(List.of());

        assertEquals("제목", service.get(1, null).getTitle());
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
    void 없는_질문에_답변하면_404() {
        when(qnaMapper.findById(9)).thenReturn(null);

        ApiException e = assertThrows(ApiException.class,
                () -> service.addAnswer(member("admin", "ADMIN"), 9, new QnaAnswerForm("답변")));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatus());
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
    void 사용자_API로는_관리자도_남의_질문을_못_지운다() {
        when(qnaMapper.findById(1)).thenReturn(question(1, "writer", false, 0));

        ApiException e = assertThrows(ApiException.class, () -> service.remove(member("admin", "ADMIN"), 1));
        assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
        verify(qnaMapper, never()).delete(1);
    }

    @Test
    void 작성자는_삭제할_수_있다() {
        when(qnaMapper.findById(1)).thenReturn(question(1, "writer", false, 0));

        service.remove(member("writer", "USER"), 1);

        verify(qnaMapper).delete(1);
    }

    @Test
    void 관리자_삭제는_소유자_검사_없이_지운다() {
        when(qnaMapper.findById(1)).thenReturn(question(1, "writer", false, 0));

        QnaQuestion removed = service.removeByAdmin(1);

        assertEquals("writer", removed.getUserId());
        verify(qnaMapper).delete(1);
    }

    @Test
    void 관리자_삭제도_없는_질문은_404() {
        when(qnaMapper.findById(9)).thenReturn(null);

        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> service.removeByAdmin(9)).getStatus());
    }

    @Test
    void 없는_질문은_404() {
        when(qnaMapper.findById(9)).thenReturn(null);

        ApiException e = assertThrows(ApiException.class, () -> service.get(9, null));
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

    @Test
    void 비밀_질문_검색은_목록과_개수에_같은_권한_조건을_쓴다() throws Exception {
        var config = new org.apache.ibatis.session.Configuration();
        config.getTypeAliasRegistry().registerAlias(QnaSearch.class);
        config.getTypeAliasRegistry().registerAlias(QnaQuestion.class);
        config.getTypeAliasRegistry().registerAlias(QnaAnswer.class);
        String resource = "mappers/QnaMapper.xml";
        try (var xml = org.apache.ibatis.io.Resources.getResourceAsStream(resource)) {
            new org.apache.ibatis.builder.xml.XMLMapperBuilder(xml, config, resource, config.getSqlFragments()).parse();
        }
        var condition = new QnaSearch();
        condition.setWord("검색어");
        condition.setKey("content");
        for (String method : List.of("search", "count")) {
            var query = config.getMappedStatement(QnaMapper.class.getName() + "." + method);
            condition.setAdmin(false);
            condition.setViewerId(null);
            assertTrue(query.getBoundSql(condition).getSql().contains("q.is_secret = 0"));
            condition.setViewerId("writer");
            assertTrue(query.getBoundSql(condition).getSql().contains("OR q.user_id = ?"));
            condition.setAdmin(true);
            assertFalse(query.getBoundSql(condition).getSql().contains("q.is_secret = 0"));
        }
    }

}
