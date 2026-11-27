package com.ssafy.bu0305.model.service;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.auth.Viewer;
import com.ssafy.bu0305.model.dto.ViewTarget;
import com.ssafy.bu0305.model.mapper.ViewLogMapper;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class ViewCountServiceImpl implements ViewCountService {

    /** 같은 시청자의 재조회를 한 번으로 묶는 구간 */
    static final Duration SLOT = Duration.ofMinutes(30);
    /** 조회 기록 보관 기간 */
    static final Duration KEEP = Duration.ofDays(7);

    private final ViewLogMapper viewLogMapper;
    private final Clock clock;

    @Autowired
    public ViewCountServiceImpl(ViewLogMapper viewLogMapper) {
        this(viewLogMapper, Clock.system(ZoneId.of("Asia/Seoul")));
    }

    ViewCountServiceImpl(ViewLogMapper viewLogMapper, Clock clock) {
        this.viewLogMapper = viewLogMapper;
        this.clock = clock;
    }

    @Override
    @Transactional
    public boolean countView(ViewTarget target, int targetId, Viewer viewer) {
        if (viewer == null || !viewer.countable()) {
            return false;
        }
        if (viewLogMapper.insertIgnore(target, targetId, viewer.key(), slotStart(now())) == 0) {
            return false; // 이 구간에 이미 셈 (새로고침·탭 여러 개·기기 여러 대)
        }
        viewLogMapper.increaseHit(target, targetId);
        return true;
    }

    @Override
    @Transactional
    public boolean countEngaged(ViewTarget target, int targetId, Viewer viewer) {
        if (viewer == null || !viewer.countable()) {
            return false;
        }
        if (viewLogMapper.markEngaged(target, targetId, viewer.key(), now().minus(SLOT)) == 0) {
            return false; // 조회 기록이 없거나 이미 참여로 셈
        }
        viewLogMapper.increaseEngagedHit(target, targetId);
        return true;
    }

    /** 매일 04:10 보관 기간이 지난 조회 기록 정리 */
    @Scheduled(cron = "0 10 4 * * *", zone = "Asia/Seoul")
    public void purgeOldLogs() {
        int deleted = viewLogMapper.deleteBefore(now().minus(KEEP));
        log.info("[view] 오래된 조회 기록 {}건 삭제", deleted);
    }

    /** 30분 단위로 내림 : 10:47 → 10:30 */
    static LocalDateTime slotStart(LocalDateTime t) {
        LocalDateTime hour = t.truncatedTo(ChronoUnit.HOURS);
        long minutes = Duration.between(hour, t).toMinutes();
        return hour.plusMinutes(minutes - minutes % SLOT.toMinutes());
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);
    }
}
