package com.ssafy.bu0305.controller.api;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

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
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.Notice;
import com.ssafy.bu0305.model.dto.NoticeSearch;
import com.ssafy.bu0305.model.dto.PageResponse;
import com.ssafy.bu0305.model.service.NoticeService;

import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** 공지사항 (F109) : 조회·검색은 공개, 등록·수정·삭제는 관리자 (서비스에서 한 번 더 확인) */
@RestController
@RequestMapping("/api/notices")
@RequiredArgsConstructor
public class NoticeRestController {

    private static final String VIEWED = "viewedNotices";

    private final NoticeService noticeService;

    /** 제목+본문 검색, 상단 고정 공지가 먼저 */
    @GetMapping
    public PageResponse<Notice> list(@ModelAttribute NoticeSearch cond) {
        return noticeService.list(cond);
    }

    @GetMapping("/{id:\\d+}")
    public Notice detail(@PathVariable int id, HttpSession session) {
        @SuppressWarnings("unchecked")
        Set<Integer> viewed = (Set<Integer>) session.getAttribute(VIEWED);
        if (viewed == null) {
            viewed = new HashSet<>();
            session.setAttribute(VIEWED, viewed);
        }
        return noticeService.get(id, viewed.add(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Integer> write(@LoginMember Member login, @Valid @RequestBody Notice notice) {
        return Map.of("id", noticeService.write(login, notice));
    }

    @PutMapping("/{id:\\d+}")
    public Map<String, String> modify(@LoginMember Member login, @PathVariable int id, @Valid @RequestBody Notice notice) {
        noticeService.modify(login, id, notice);
        return Map.of("message", "수정했어요.");
    }

    @DeleteMapping("/{id:\\d+}")
    public Map<String, String> remove(@LoginMember Member login, @PathVariable int id) {
        noticeService.remove(login, id);
        return Map.of("message", "삭제했어요.");
    }
}
