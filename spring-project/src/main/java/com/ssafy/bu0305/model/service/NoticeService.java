package com.ssafy.bu0305.model.service;

import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.Notice;
import com.ssafy.bu0305.model.dto.NoticeSearch;
import com.ssafy.bu0305.model.dto.PageResponse;

/** 공지사항 (F109) : 조회·검색은 누구나. 등록·수정·삭제는 관리자 API(/api/admin/notices)에서만 부른다 (권한은 AdminInterceptor) */
public interface NoticeService {

    PageResponse<Notice> list(NoticeSearch cond);

    Notice get(int noticeId);

    int write(Member login, Notice notice);

    void modify(Member login, int noticeId, Notice notice);

    void remove(Member login, int noticeId);
}
