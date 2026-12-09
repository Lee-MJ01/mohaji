package com.ssafy.bu0305.notification;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

/** 인앱 알림 서비스 구현 (F8·D7) — 테이블 미적용 상태에서도 기존 기능을 방해하지 않는다 */
@Service
@RequiredArgsConstructor
public class NotificationServiceImpl implements NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationServiceImpl.class);
    private static final int DEFAULT_LIMIT = 30;
    private static final int MAX_LIMIT = 50;

    private final NotificationMapper mapper;
    private volatile boolean tableReady = false;

    @Override
    public void notify(String recipientId, String type, String title, String body, String link, String actorId) {
        if (recipientId == null || recipientId.isBlank()) {
            return;
        }
        if (actorId != null && recipientId.equalsIgnoreCase(actorId)) {
            return;
        }
        if (!isTableReady()) {
            return;
        }
        Notification n = new Notification();
        n.setUserId(recipientId);
        n.setType(cut(type, 30));
        n.setTitle(cut(title, 100));
        n.setBody(cut(body, 250));
        n.setLink(safeLink(link));
        n.setActorId(cut(actorId, 20));
        try {
            mapper.insert(n);
        } catch (DataAccessException e) {
            log.warn("알림 저장 건너뜀 (type={}): {}", type, e.getMessage());
        }
    }

    @Override
    public int unreadCount(String userId) {
        if (!isTableReady()) {
            return 0;
        }
        return mapper.countUnread(userId);
    }

    @Override
    public NotificationList list(String userId, boolean unreadOnly, int limit) {
        if (!isTableReady()) {
            return new NotificationList(List.of(), 0);
        }
        int safeLimit = limit <= 0 ? DEFAULT_LIMIT : Math.min(limit, MAX_LIMIT);
        List<Notification> items = mapper.list(userId, unreadOnly, safeLimit);
        int unread = mapper.countUnread(userId);
        return new NotificationList(items, unread);
    }

    @Override
    public int markRead(String userId, long notificationId) {
        if (!isTableReady()) {
            return 0;
        }
        mapper.markRead(notificationId, userId);
        return mapper.countUnread(userId);
    }

    @Override
    public int markAllRead(String userId) {
        if (!isTableReady()) {
            return 0;
        }
        mapper.markAllRead(userId);
        return 0;
    }

    @Override
    public int remove(String userId, long notificationId) {
        if (!isTableReady()) {
            return 0;
        }
        mapper.delete(notificationId, userId);
        return mapper.countUnread(userId);
    }

    private boolean isTableReady() {
        if (tableReady) {
            return true;
        }
        try {
            if (mapper.countTable() > 0) {
                tableReady = true;
                return true;
            }
        } catch (DataAccessException e) {
            log.debug("알림 테이블 확인 실패: {}", e.getMessage());
        }
        return false;
    }

    private String cut(String s, int max) {
        if (s == null) return null;
        String t = s.trim();
        if (t.isEmpty()) return null;
        return t.length() <= max ? t : t.substring(0, max);
    }

    private String safeLink(String link) {
        if (link == null || !link.startsWith("/") || link.startsWith("//")) {
            return null;
        }
        return cut(link, 200);
    }
}
