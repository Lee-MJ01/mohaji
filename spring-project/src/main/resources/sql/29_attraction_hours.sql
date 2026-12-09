-- =====================================================================
-- 29_attraction_hours.sql : F4·D6 관광지 영업시간·휴무일·브레이크타임 DB 캐시
-- 실행 : mysql -ussafy -p --default-character-set=utf8mb4 ssafy_trip < 29_attraction_hours.sql
-- CREATE TABLE IF NOT EXISTS 로 다시 실행해도 안전하다.
-- =====================================================================
SET NAMES utf8mb4;
USE ssafy_trip;

CREATE TABLE IF NOT EXISTS attraction_hours (
  attraction_no  INT          PRIMARY KEY,
  content_id     INT          NULL COMMENT '관광공사 contentId',
  open_hours     VARCHAR(300) NULL COMMENT '영업·이용시간 요약',
  rest_date      VARCHAR(200) NULL COMMENT '휴무일 안내 요약',
  break_time     VARCHAR(120) NULL COMMENT '브레이크타임 요약 (예: 15:00~17:00)',
  closed_days    VARCHAR(30)  NULL COMMENT '정기 휴무 요일 목록 CSV (예: MON,TUE)',
  fetched_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '마지막 조회 시각',
  status         VARCHAR(16)  NOT NULL DEFAULT 'OK' COMMENT 'OK(정보 있음), EMPTY(조회 완료·항목 없음)',
  INDEX idx_attraction_hours_fetched (fetched_at),
  CONSTRAINT fk_attraction_hours_attr FOREIGN KEY (attraction_no) REFERENCES attractions(no) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT '관광지 영업시간·휴무일 캐시 (관광공사 detailIntro2)';
