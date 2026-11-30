package com.ssafy.bu0305.model.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.model.dto.AdminLog;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.mapper.AdminLogMapper;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminLogServiceImpl implements AdminLogService {

    private static final int MAX_LIMIT = 100;

    private final AdminLogMapper adminLogMapper;

    @Override
    @Transactional
    public void record(Member admin, String action, String targetType, Object targetId, String summary) {
        AdminLog log = new AdminLog();
        log.setAdminId(admin.getUserId());
        log.setAction(action);
        log.setTargetType(targetType);
        log.setTargetId(targetId == null ? null : cut(String.valueOf(targetId), 40));
        log.setSummary(cut(summary, 200));
        adminLogMapper.insert(log);
    }

    @Override
    public List<AdminLog> recent(int limit) {
        return adminLogMapper.selectRecent(Math.min(Math.max(limit, 1), MAX_LIMIT));
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
