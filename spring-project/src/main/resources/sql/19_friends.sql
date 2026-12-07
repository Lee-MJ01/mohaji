-- =====================================================================
-- 19_friends.sql : 친구 (가벼운 친구 기능 — 요청·수락·목록, 여행방에 친구 바로 넣기)
-- 실행 : mysql -ussafy -pssafy --default-character-set=utf8mb4 ssafy_trip < 19_friends.sql
-- 18 다음에 한 번만 실행한다. CREATE TABLE IF NOT EXISTS 라 다시 실행해도 안전하다.
-- 한 쌍은 한 줄 : (user_lo, user_hi) = 두 아이디의 작은 쪽·큰 쪽 → A→B 와 B→A 요청이 같이 생기지 않는다.
--   (생성 열 + CASCADE 외래 키는 MySQL 이 막아서, 서비스가 순서를 맞춰 넣고 CHECK 로 지킨다)
-- requester_id 는 둘 중 요청한 사람. 수락하면 status = ACCEPTED, 거절·취소·끊기는 행 삭제.
-- 회원 탈퇴 시 CASCADE 로 함께 지워진다.
-- =====================================================================
SET NAMES utf8mb4;
USE ssafy_trip;

CREATE TABLE IF NOT EXISTS friendships (
  user_lo      VARCHAR(20) NOT NULL COMMENT '두 아이디 중 작은 쪽 (members.user_id)',
  user_hi      VARCHAR(20) NOT NULL COMMENT '두 아이디 중 큰 쪽 (members.user_id)',
  requester_id VARCHAR(20) NOT NULL COMMENT '요청한 사람 (user_lo 또는 user_hi)',
  status       ENUM('PENDING','ACCEPTED') NOT NULL DEFAULT 'PENDING' COMMENT '대기 / 친구',
  created_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '요청한 시각',
  accepted_at  DATETIME DEFAULT NULL COMMENT '수락한 시각',
  PRIMARY KEY (user_lo, user_hi),
  INDEX friendships_hi_idx (user_hi),
  CONSTRAINT friendships_order_ck CHECK (user_lo < user_hi),
  CONSTRAINT friendships_requester_ck CHECK (requester_id = user_lo OR requester_id = user_hi),
  CONSTRAINT friendships_lo_fk FOREIGN KEY (user_lo) REFERENCES members(user_id) ON DELETE CASCADE,
  CONSTRAINT friendships_hi_fk FOREIGN KEY (user_hi) REFERENCES members(user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT '친구 (요청·수락)';
