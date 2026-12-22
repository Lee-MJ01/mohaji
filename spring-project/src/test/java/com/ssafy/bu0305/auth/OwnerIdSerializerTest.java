package com.ssafy.bu0305.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.servlet.HandlerMapping;

import com.ssafy.bu0305.config.SessionConst;
import com.ssafy.bu0305.model.dto.Board;
import com.ssafy.bu0305.model.dto.Comment;
import com.ssafy.bu0305.model.dto.Hotplace;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.Notice;
import com.ssafy.bu0305.model.dto.Plan;
import com.ssafy.bu0305.model.dto.QnaAnswer;
import com.ssafy.bu0305.model.dto.QnaQuestion;

import tools.jackson.databind.json.JsonMapper;

class OwnerIdSerializerTest {

    private final JsonMapper json = JsonMapper.builder().build();

    @AfterEach
    void clearRequest() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void 모든_공개_콘텐츠는_작성자_또는_관리자_API에만_아이디를_준다() {
        Plan plan = new Plan();
        Board board = new Board();
        Comment comment = new Comment();
        Hotplace hotplace = new Hotplace();
        Notice notice = new Notice();
        QnaQuestion question = new QnaQuestion();
        QnaAnswer answer = new QnaAnswer();
        plan.setUserId("owner");
        board.setUserId("owner");
        comment.setUserId("owner");
        hotplace.setUserId("owner");
        hotplace.setOriginalName("사진 원본.jpg");
        notice.setUserId("owner");
        question.setUserId("owner");
        answer.setUserId("owner");
        var items = List.of(plan, board, comment, hotplace, notice, question, answer);
        assertIds(items, false);

        var request = new MockHttpServletRequest("GET", "/api/qna");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        assertIds(items, false);
        assertThat(request.getSession(false)).isNull();

        request.getSession().setAttribute(SessionConst.LOGIN_ADMIN, member("admin"));
        request.getSession().setAttribute(SessionConst.LOGIN_MEMBER, member("viewer"));
        assertIds(items, false);

        request.getSession().setAttribute(SessionConst.LOGIN_MEMBER, member("owner"));
        assertIds(items, true);

        request.getSession().removeAttribute(SessionConst.LOGIN_MEMBER);
        request.setRequestURI("/api/admin/qna/1");
        request.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, "/api/admin/qna/{id}");
        assertIds(items, true);
        assertThat(json.valueToTree(hotplace).has("originalName")).isFalse();
    }

    private void assertIds(List<?> items, boolean visible) {
        for (Object item : items) {
            var result = json.valueToTree(item);
            assertThat(result.has("userId")).isTrue();
            if (visible) {
                assertThat(result.get("userId").asString()).isEqualTo("owner");
            } else {
                assertThat(result.get("userId").isNull()).isTrue();
            }
        }
    }

    private Member member(String id) {
        Member member = new Member();
        member.setUserId(id);
        return member;
    }
}
