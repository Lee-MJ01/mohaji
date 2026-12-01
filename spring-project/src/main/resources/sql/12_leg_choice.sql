-- =====================================================================
-- 12_leg_choice.sql : 구간마다 고른 이동 경로 (로드맵 2 — 길 최적화, 이동 방법 고르기)
-- 실행 : mysql -ussafy -pssafy --default-character-set=utf8mb4 ssafy_trip < 12_leg_choice.sql
-- 11_plan_transits.sql 다음에 한 번만 실행한다 (컬럼 추가는 다시 실행하면 "Duplicate column" 오류).
-- 값은 화면이 만든 JSON 스냅샷 { ft, mode, label, minutes, meters, fare, transfers, steps, path } 이다.
-- ft(출발·도착 좌표) 가 지금 구간과 다르면 화면이 무시하고 "자동(가장 빠른 경로)" 으로 돌아간다.
-- =====================================================================
SET NAMES utf8mb4;
USE ssafy_trip;

ALTER TABLE plan_items
  ADD COLUMN leg_choice TEXT NULL COMMENT '앞 장소 → 이 장소 구간에서 고른 경로 (JSON), NULL = 자동' AFTER leg_mode;

ALTER TABLE plan_transits
  ADD COLUMN in_choice  TEXT NULL COMMENT '앞 장소 → 출발역 구간에서 고른 경로 (JSON)' AFTER to_lng,
  ADD COLUMN out_choice TEXT NULL COMMENT '도착역 → 첫 장소 구간에서 고른 경로 (JSON)' AFTER in_choice;
