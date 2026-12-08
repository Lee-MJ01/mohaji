-- =====================================================================
-- 22_room_manager.sql : 여행방 공동 방장 역할·권한 요청
-- 실행 : mysql -ussafy -p --default-character-set=utf8mb4 ssafy_trip < 22_room_manager.sql
-- MODIFY 및 CREATE TABLE IF NOT EXISTS 로 다시 실행해도 안전하다.
-- =====================================================================
SET NAMES utf8mb4;
USE ssafy_trip;
-- 공동 방장 : 날짜·예산을 정할 수 있는 멤버 (방장 넘기기·내보내기·방 삭제는 방장만)
ALTER TABLE trip_room_members MODIFY role ENUM('OWNER','MANAGER','EDITOR') NOT NULL DEFAULT 'EDITOR' COMMENT '방장 / 공동 방장 / 편집자';

CREATE TABLE IF NOT EXISTS room_permission_requests (
  request_id  BIGINT AUTO_INCREMENT PRIMARY KEY,
  room_id     CHAR(36)    NOT NULL,
  user_id     VARCHAR(20) NOT NULL,
  status      ENUM('PENDING','APPROVED','REJECTED') NOT NULL DEFAULT 'PENDING',
  created_at  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  decided_at  DATETIME    NULL,
  INDEX room_perm_room_idx (room_id, status),
  CONSTRAINT room_perm_room_fk FOREIGN KEY (room_id) REFERENCES trip_rooms(room_id) ON DELETE CASCADE,
  CONSTRAINT room_perm_user_fk FOREIGN KEY (user_id) REFERENCES members(user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT '여행방 공동 방장 권한 요청';
