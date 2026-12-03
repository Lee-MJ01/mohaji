-- =====================================================================
-- 16_day_plan.sql : Day 별 출발 시각 (편집기 시간표 보기, 로드맵 2 — 길 최적화 후속)
-- 실행 : mysql -ussafy -pssafy --default-character-set=utf8mb4 ssafy_trip < 16_day_plan.sql
-- 14_plan_uid.sql (팀원 15번이 있으면 그다음) 뒤에 한 번만 실행한다 (컬럼 추가는 다시 실행하면 "Duplicate column" 오류).
-- day_starts : Day 순서대로 "HH:mm" 을 쉼표로 이은 값, 빈 칸 = 계획의 하루 시작(day_start) 그대로. 예) "10:00,,08:30"
-- =====================================================================
SET NAMES utf8mb4;
USE ssafy_trip;

ALTER TABLE plans
  ADD COLUMN day_starts VARCHAR(200) NULL COMMENT 'Day 별 출발 시각 "HH:mm" 쉼표 목록, 빈 칸 = day_start' AFTER day_start;
