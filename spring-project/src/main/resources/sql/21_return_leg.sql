-- =====================================================================
-- 21_return_leg.sql : 마지막 장소 → 귀가지(같은 지역) 구간의 이동 방법 (로드맵 3-2 남은 부분)
-- 실행 : mysql -ussafy -pssafy --default-character-set=utf8mb4 ssafy_trip < 21_return_leg.sql
-- 18_plan_endpoints.sql 뒤에 한 번만 실행한다 (컬럼 추가는 다시 실행하면 "Duplicate column" 오류).
-- 장소 사이 구간은 도착 장소의 leg_mode·leg_choice 에 두지만, 귀가지는 장소 행이 없어 계획에 둔다.
-- return_leg_mode : CAR · TRANSIT · WALK, NULL = 자동 / return_leg_choice : 고른 경로 JSON (12_leg_choice.sql 과 같은 모양)
-- 귀가지가 다른 지역이면 이 값 대신 귀가 교통편(plan_transits.to_region_id IS NULL)을 쓴다.
-- =====================================================================
SET NAMES utf8mb4;
USE ssafy_trip;

ALTER TABLE plans
  ADD COLUMN return_leg_mode   VARCHAR(10) NULL COMMENT '마지막 장소 → 귀가지 이동 수단, NULL = 자동' AFTER return_to,
  ADD COLUMN return_leg_choice TEXT        NULL COMMENT '마지막 장소 → 귀가지 고른 경로 (JSON)' AFTER return_leg_mode;
