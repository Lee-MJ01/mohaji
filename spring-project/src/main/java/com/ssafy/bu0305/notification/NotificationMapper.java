package com.ssafy.bu0305.notification;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 인앱 알림 매퍼 (F8·D7) */
@Mapper
public interface NotificationMapper {

    /** 28_notifications.sql 적용 여부 확인 */
    int countTable();

    int insert(Notification notification);

    List<Notification> list(@Param("userId") String userId,
            @Param("unreadOnly") boolean unreadOnly,
            @Param("limit") int limit);

    int countUnread(@Param("userId") String userId);

    int markRead(@Param("notificationId") long notificationId, @Param("userId") String userId);

    int markAllRead(@Param("userId") String userId);

    int delete(@Param("notificationId") long notificationId, @Param("userId") String userId);
}
