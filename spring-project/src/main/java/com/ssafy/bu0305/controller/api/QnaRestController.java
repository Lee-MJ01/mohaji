package com.ssafy.bu0305.controller.api;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.bu0305.auth.LoginMember;
import com.ssafy.bu0305.auth.Viewer;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.PageResponse;
import com.ssafy.bu0305.model.dto.QnaAnswerForm;
import com.ssafy.bu0305.model.dto.QnaForm;
import com.ssafy.bu0305.model.dto.QnaQuestion;
import com.ssafy.bu0305.model.dto.QnaSearch;
import com.ssafy.bu0305.model.dto.ViewTarget;
import com.ssafy.bu0305.model.service.QnaService;
import com.ssafy.bu0305.model.service.ViewCountService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** QnA 게시판 (F115) : 목록·상세는 공개(비밀글은 서비스에서 판단), 쓰기는 로그인, 답변은 관리자 */
@RestController
@RequestMapping("/api/qna")
@RequiredArgsConstructor
public class QnaRestController {

    private final QnaService qnaService;
    private final ViewCountService viewCountService;

    @GetMapping
    public PageResponse<QnaQuestion> list(@ModelAttribute QnaSearch cond, @LoginMember(required = false) Member login) {
        return qnaService.list(cond, login);
    }

    /** 상세 : 비밀 질문 권한을 통과한 경우에만 조회수를 센다 (같은 시청자 30분 1회, 봇 제외) */
    @GetMapping("/{id:\\d+}")
    public QnaQuestion detail(@PathVariable int id, @LoginMember(required = false) Member login, Viewer viewer) {
        QnaQuestion q = qnaService.get(id, login);
        if (viewCountService.countView(ViewTarget.QNA, id, viewer)) {
            q.setHit(q.getHit() + 1);
        }
        return q;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Integer> write(@LoginMember Member login, @Valid @RequestBody QnaForm form) {
        return Map.of("qnaId", qnaService.write(login, form));
    }

    @PutMapping("/{id:\\d+}")
    public Map<String, String> modify(@LoginMember Member login, @PathVariable int id, @Valid @RequestBody QnaForm form) {
        qnaService.modify(login, id, form);
        return Map.of("message", "수정했어요.");
    }

    @DeleteMapping("/{id:\\d+}")
    public Map<String, String> remove(@LoginMember Member login, @PathVariable int id) {
        qnaService.remove(login, id);
        return Map.of("message", "삭제했어요.");
    }

    // ---------- 답변 (관리자) ----------

    @PostMapping("/{id:\\d+}/answers")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Integer> addAnswer(@LoginMember Member login, @PathVariable int id,
            @Valid @RequestBody QnaAnswerForm form) {
        return Map.of("answerId", qnaService.addAnswer(login, id, form));
    }

    @PutMapping("/answers/{answerId:\\d+}")
    public Map<String, String> modifyAnswer(@LoginMember Member login, @PathVariable int answerId,
            @Valid @RequestBody QnaAnswerForm form) {
        qnaService.modifyAnswer(login, answerId, form);
        return Map.of("message", "수정했어요.");
    }

    @DeleteMapping("/answers/{answerId:\\d+}")
    public Map<String, String> removeAnswer(@LoginMember Member login, @PathVariable int answerId) {
        qnaService.removeAnswer(login, answerId);
        return Map.of("message", "삭제했어요.");
    }
}
