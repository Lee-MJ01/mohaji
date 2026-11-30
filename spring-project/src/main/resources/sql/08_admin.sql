-- =====================================================================
-- 08_admin.sql : 관리자 분리 (3단계) — 관리 기록(감사 로그)
-- 실행 : mysql -ussafy -pssafy --default-character-set=utf8mb4 ssafy_trip < 08_admin.sql
-- 00 ~ 07 다음에 실행한다. CREATE TABLE IF NOT EXISTS 라 다시 실행해도 안전하다.
-- members 테이블은 바꾸지 않는다 (관리자 계정 = members.role='ADMIN').
-- "만든 사람" 은 admin_logs 에서 action='ACCOUNT_CREATE' AND target_id=<아이디> 로 찾는다.
-- =====================================================================
SET NAMES utf8mb4;
USE ssafy_trip;

CREATE TABLE IF NOT EXISTS admin_logs (
  log_id      INT          AUTO_INCREMENT PRIMARY KEY,
  admin_id    VARCHAR(20)  NOT NULL COMMENT '작업한 관리자 (members.user_id)',
  action      VARCHAR(30)  NOT NULL COMMENT 'NOTICE_CREATE, ANSWER_DELETE, ACCOUNT_CREATE ...',
  target_type VARCHAR(20)  DEFAULT NULL COMMENT 'NOTICE, QNA, ANSWER, BOARD, COMMENT, HOTPLACE, ATTRACTION, NEWS, ACCOUNT',
  target_id   VARCHAR(40)  DEFAULT NULL,
  summary     VARCHAR(200) DEFAULT NULL COMMENT '화면에 보여줄 한 줄 설명',
  created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX admin_logs_created_idx (created_at),
  CONSTRAINT admin_logs_member_fk FOREIGN KEY (admin_id) REFERENCES members(user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT '관리 기록 (감사 로그)';
