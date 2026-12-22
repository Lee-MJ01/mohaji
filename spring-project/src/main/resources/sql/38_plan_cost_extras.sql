-- =====================================================================
-- 38_plan_cost_extras.sql : 계획 경비에 시내 교통비·주차비 반영
-- 실행 : mysql -ussafy -pssafy --default-character-set=utf8mb4 ssafy_trip < 38_plan_cost_extras.sql
-- 00 ~ 37 다음에 한 번만 실행한다 (컬럼 추가는 다시 실행하면 "Duplicate column" 오류).
-- 경비(1인 기준) = 장소 비용(plan_items.cost) + 도시 간 교통편 요금(plan_transits.fare)
--                 + 시내 교통비(move_fare) + 주차비 추정(parking_cost).
-- 시내 교통비·주차비는 길찾기·주차장 조회 결과라 서버가 다시 계산하지 않고, 편집 화면이 저장할 때 보낸다.
-- move_fare_public : 출발지·귀가지(집 주소일 수 있다)와 이어진 구간을 뺀 값 — 남에게 보여 주는 목록·상세용.
-- NULL = 아직 계산한 적 없음 (예전 계획 · 여행방 계획안). 목록 합계에서는 0 으로 본다.
-- =====================================================================
SET NAMES utf8mb4;
USE ssafy_trip;

ALTER TABLE plans
  ADD COLUMN move_fare        INT NULL COMMENT '시내 교통비 (대중교통 요금·자동차 통행료) 1인 기준' AFTER return_leg_choice,
  ADD COLUMN move_fare_public INT NULL COMMENT '시내 교통비 중 출발지·귀가지 구간을 뺀 값' AFTER move_fare,
  ADD COLUMN parking_cost     INT NULL COMMENT '자동차로 도착하는 장소의 가장 가까운 주차장 예상 주차비 합계' AFTER move_fare_public;
