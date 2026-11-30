package com.ssafy.bu0305.controller.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.bu0305.auth.Viewer;
import com.ssafy.bu0305.model.dto.Notice;
import com.ssafy.bu0305.model.dto.NoticeSearch;
import com.ssafy.bu0305.model.dto.PageResponse;
import com.ssafy.bu0305.model.dto.ViewTarget;
import com.ssafy.bu0305.model.service.NoticeService;
import com.ssafy.bu0305.model.service.ViewCountService;

import lombok.RequiredArgsConstructor;

/** 공지사항 (F109) : 조회·검색은 공개. 등록·수정·삭제는 관리자 API(/api/admin/notices)로 옮겼다 */
@RestController
@RequestMapping("/api/notices")
@RequiredArgsConstructor
public class NoticeRestController {

    private final NoticeService noticeService;
    private final ViewCountService viewCountService;

    /** 제목+본문 검색, 상단 고정 공지가 먼저 */
    @GetMapping
    public PageResponse<Notice> list(@ModelAttribute NoticeSearch cond) {
        return noticeService.list(cond);
    }

    @GetMapping("/{id:\\d+}")
    public Notice detail(@PathVariable int id, Viewer viewer) {
        Notice notice = noticeService.get(id);
        if (viewCountService.countView(ViewTarget.NOTICE, id, viewer)) {
            notice.setHit(notice.getHit() + 1);
        }
        return notice;
    }
}
