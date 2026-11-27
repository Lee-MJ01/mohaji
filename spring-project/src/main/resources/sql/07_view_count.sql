-- =====================================================================
-- 07_view_count.sql : 조회수 집계 (유튜브식 2단계 — 공개 조회수 hit + 참여 조회수 engaged_hit)
-- 실행 : mysql -ussafy -pssafy --default-character-set=utf8mb4 ssafy_trip < 07_view_count.sql
-- 00 ~ 06 다음에 한 번만 실행한다 (컬럼 추가는 다시 실행하면 "Duplicate column" 오류).
-- =====================================================================
SET NAMES utf8mb4;
USE ssafy_trip;

-- 조회 기록 : 같은 시청자 + 같은 대상 + 같은 30분 구간은 한 줄 (UNIQUE + INSERT IGNORE 로 1회만 센다)
CREATE TABLE IF NOT EXISTS view_logs (
  log_id      BIGINT AUTO_INCREMENT PRIMARY KEY,
  target_type VARCHAR(10)  NOT NULL COMMENT 'BOARD, NOTICE, QNA, HOTPLACE, PLAN',
  target_id   INT          NOT NULL,
  viewer_key  VARCHAR(80)  NOT NULL COMMENT 'm:회원ID 또는 s:세션ID',
  slot_start  DATETIME     NOT NULL COMMENT '30분 구간 시작 시각',
  viewed_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  engaged     TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '10초 이상 머물러 참여 조회로 센 기록',
  UNIQUE KEY view_logs_once_uk (target_type, target_id, viewer_key, slot_start),
  INDEX view_logs_viewed_idx (viewed_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT '조회 기록 (7일 보관)';

ALTER TABLE boards        ADD COLUMN engaged_hit INT NOT NULL DEFAULT 0 COMMENT '참여 조회수' AFTER hit;
ALTER TABLE notices       ADD COLUMN engaged_hit INT NOT NULL DEFAULT 0 COMMENT '참여 조회수' AFTER hit;
ALTER TABLE qna_questions ADD COLUMN engaged_hit INT NOT NULL DEFAULT 0 COMMENT '참여 조회수' AFTER hit;

ALTER TABLE hotplaces
  ADD COLUMN hit         INT NOT NULL DEFAULT 0 COMMENT '공개 조회수' AFTER like_count,
  ADD COLUMN engaged_hit INT NOT NULL DEFAULT 0 COMMENT '참여 조회수' AFTER hit;

ALTER TABLE plans
  ADD COLUMN hit         INT NOT NULL DEFAULT 0 COMMENT '공개 조회수' AFTER is_public,
  ADD COLUMN engaged_hit INT NOT NULL DEFAULT 0 COMMENT '참여 조회수' AFTER hit;
