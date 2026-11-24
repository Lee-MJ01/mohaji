package com.ssafy.bu0305.model.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.Notice;
import com.ssafy.bu0305.model.dto.NoticeSearch;
import com.ssafy.bu0305.model.dto.PageResponse;
import com.ssafy.bu0305.model.mapper.NoticeMapper;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class NoticeServiceImpl implements NoticeService {

    private static final int MAX_SIZE = 50;

    private final NoticeMapper noticeMapper;

    @Override
    public PageResponse<Notice> list(NoticeSearch cond) {
        cond.setPage(Math.max(cond.getPage(), 1));
        cond.setSize(Math.min(Math.max(cond.getSize(), 1), MAX_SIZE));
        String keyword = cond.getKeyword() == null ? "" : cond.getKeyword().trim();
        cond.setKeyword(keyword.isEmpty() ? null
                : keyword.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_"));

        int total = noticeMapper.count(cond);
        List<Notice> items = total == 0 ? List.of() : noticeMapper.selectList(cond);
        return new PageResponse<>(items, total, cond.getPage(), cond.getSize());
    }

    @Override
    @Transactional
    public Notice get(int noticeId, boolean countHit) {
        if (countHit) {
            noticeMapper.increaseHit(noticeId);
        }
        Notice n = noticeMapper.selectById(noticeId);
        if (n == null) {
            throw ApiException.notFound("공지를 찾을 수 없어요.");
        }
        return n;
    }

    @Override
    @Transactional
    public int write(Member login, Notice notice) {
        requireAdmin(login);
        validate(notice);
        notice.setUserId(login.getUserId());
        noticeMapper.insert(notice);
        return notice.getNoticeId();
    }

    @Override
    @Transactional
    public void modify(Member login, int noticeId, Notice notice) {
        requireAdmin(login);
        if (noticeMapper.selectById(noticeId) == null) {
            throw ApiException.notFound("공지를 찾을 수 없어요.");
        }
        validate(notice);
        notice.setNoticeId(noticeId);
        noticeMapper.update(notice);
    }

    @Override
    @Transactional
    public void remove(Member login, int noticeId) {
        requireAdmin(login);
        if (noticeMapper.delete(noticeId) == 0) {
            throw ApiException.notFound("공지를 찾을 수 없어요.");
        }
    }

    private void requireAdmin(Member login) {
        if (login == null || !login.isAdmin()) {
            throw ApiException.forbidden("관리자만 할 수 있어요.");
        }
    }

    private void validate(Notice notice) {
        String title = notice.getTitle() == null ? "" : notice.getTitle().trim();
        String content = notice.getContent() == null ? "" : notice.getContent().trim();
        if (title.isEmpty() || title.length() > 100) {
            throw ApiException.badRequest("제목은 1~100자로 입력해 주세요.");
        }
        if (content.isEmpty() || content.length() > 5000) {
            throw ApiException.badRequest("내용은 1~5000자로 입력해 주세요.");
        }
        notice.setTitle(title);
        notice.setContent(content);
        if (notice.getPinned() == null) {
            notice.setPinned(false);
        }
    }
}
