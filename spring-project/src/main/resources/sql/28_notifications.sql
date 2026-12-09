-- =====================================================================
-- 28_notifications.sql : F8·D7 인앱 알림 센터
-- 실행 : mysql -ussafy -p --default-character-set=utf8mb4 ssafy_trip < 28_notifications.sql
-- CREATE TABLE IF NOT EXISTS 로 다시 실행해도 안전하다.
-- =====================================================================
SET NAMES utf8mb4;
USE ssafy_trip;

CREATE TABLE IF NOT EXISTS notifications (
  notification_id BIGINT       AUTO_INCREMENT PRIMARY KEY,
  user_id         VARCHAR(20)  NOT NULL COMMENT '알림을 받는 회원',
  type            VARCHAR(30)  NOT NULL COMMENT 'FRIEND_REQUEST, FRIEND_ACCEPTED, ROOM_INVITE, ROOM_PERMISSION_REQUEST, ROOM_PERMISSION_DECIDED, ROOM_NUDGE, QNA_ANSWER, BOARD_COMMENT',
  title           VARCHAR(100) NOT NULL COMMENT '알림 제목',
  body            VARCHAR(250) NULL COMMENT '알림 내용 요약',
  link            VARCHAR(200) NULL COMMENT '이동할 내부 경로',
  actor_id        VARCHAR(20)  NULL COMMENT '알림을 발생시킨 회원 (선택)',
  is_read         TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '읽음 여부',
  created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_notifications_user_read (user_id, is_read, notification_id DESC),
  INDEX idx_notifications_user_list (user_id, notification_id DESC),
  CONSTRAINT fk_notifications_user FOREIGN KEY (user_id) REFERENCES members(user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT '회원 인앱 알림';
