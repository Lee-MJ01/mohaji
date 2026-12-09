package com.ssafy.bu0305.notification;

import java.time.LocalDateTime;

import lombok.Data;

/** 인앱 알림 1건 (F8·D7) */
@Data
public class Notification {
    private Long notificationId;
    private String userId;
    private String type;
    private String title;
    private String body;
    private String link;
    private String actorId;
    private boolean read;
    private LocalDateTime createdAt;
}
