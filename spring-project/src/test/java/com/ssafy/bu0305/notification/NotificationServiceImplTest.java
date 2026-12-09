package com.ssafy.bu0305.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** 인앱 알림 서비스 단위 테스트 (F8·D7) */
@ExtendWith(MockitoExtension.class)
class NotificationServiceImplTest {

    @Mock
    NotificationMapper mapper;

    NotificationServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new NotificationServiceImpl(mapper);
    }

    @Test
    void notify_skipsSelfAndUnsafeLinks() {
        when(mapper.countTable()).thenReturn(1);

        // 본인 알림은 저장하지 않음
        service.notify("u1", "BOARD_COMMENT", "댓글", "내용", "/boards/1", "u1");
        verify(mapper, never()).insert(any());

        // 외부 URL 링크는 제거하고 저장
        service.notify("u2", "FRIEND_REQUEST", "새 친구 요청", "민수님이 요청했어요", "https://evil.example", "u1");
        ArgumentCaptor<Notification> cap = ArgumentCaptor.forClass(Notification.class);
        verify(mapper).insert(cap.capture());
        assertEquals("u2", cap.getValue().getUserId());
        assertNull(cap.getValue().getLink());
    }

    @Test
    void notify_tableNotAppliedYet_gracefullySkips() {
        when(mapper.countTable()).thenReturn(0);
        service.notify("u2", "QNA_ANSWER", "답변", "답변 등록", "/qna/3", "admin");
        verify(mapper, never()).insert(any());
        assertEquals(0, service.unreadCount("u2"));
    }

    @Test
    void listAndReadAndRemove_workWhenTableReady() {
        when(mapper.countTable()).thenReturn(1);
        Notification n = new Notification();
        n.setNotificationId(10L);
        n.setTitle("새 친구 요청");
        when(mapper.list("u1", false, 30)).thenReturn(List.of(n));
        when(mapper.countUnread("u1")).thenReturn(2, 1, 0);

        var res = service.list("u1", false, 30);
        assertEquals(1, res.items().size());
        assertEquals(2, res.unreadCount());

        assertEquals(1, service.markRead("u1", 10L));
        verify(mapper).markRead(10L, "u1");

        assertEquals(0, service.markAllRead("u1"));
        verify(mapper).markAllRead("u1");

        assertEquals(0, service.remove("u1", 10L));
        verify(mapper).delete(10L, "u1");
    }
}
