package com.ssafy.bu0305.notification;

import java.util.List;

/** 인앱 알림 서비스 (F8·D7) */
public interface NotificationService {

    /**
     * 알림을 저장한다. 본인 알림·빈 수신자·테이블 미적용·일시 DB 오류 시에도 본래 작업을 막지 않는다.
     */
    void notify(String recipientId, String type, String title, String body, String link, String actorId);

    int unreadCount(String userId);

    NotificationList list(String userId, boolean unreadOnly, int limit);

    int markRead(String userId, long notificationId);

    int markAllRead(String userId);

    int remove(String userId, long notificationId);

    record NotificationList(List<Notification> items, int unreadCount) {
    }
}
