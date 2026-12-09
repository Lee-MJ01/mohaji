package com.ssafy.bu0305.controller.api;

import java.util.Map;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.bu0305.auth.LoginMember;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.notification.NotificationService;
import com.ssafy.bu0305.notification.NotificationService.NotificationList;

import lombok.RequiredArgsConstructor;

/** 인앱 알림 센터 API (F8·D7, 로그인 전용) */
@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationRestController {

    private final NotificationService notificationService;

    @GetMapping("/unread-count")
    public Map<String, Integer> unreadCount(@LoginMember Member login) {
        return Map.of("count", notificationService.unreadCount(login.getUserId()));
    }

    @GetMapping
    public NotificationList list(@LoginMember Member login,
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(defaultValue = "30") int limit) {
        return notificationService.list(login.getUserId(), unreadOnly, limit);
    }

    @PatchMapping("/{id:\\d+}/read")
    public Map<String, Integer> markRead(@LoginMember Member login, @PathVariable long id) {
        return Map.of("unreadCount", notificationService.markRead(login.getUserId(), id));
    }

    @PostMapping("/read-all")
    public Map<String, Integer> markAllRead(@LoginMember Member login) {
        return Map.of("unreadCount", notificationService.markAllRead(login.getUserId()));
    }

    @DeleteMapping("/{id:\\d+}")
    public Map<String, Integer> remove(@LoginMember Member login, @PathVariable long id) {
        return Map.of("unreadCount", notificationService.remove(login.getUserId(), id));
    }
}
