-- =====================================================================
-- 18_plan_endpoints.sql : 여행 출발지·귀가지 (로드맵 3-2)
-- 실행 : mysql -ussafy -pssafy --default-character-set=utf8mb4 ssafy_trip < 18_plan_endpoints.sql
-- 17_custom_places.sql 뒤에 한 번만 실행한다 (컬럼 추가는 다시 실행하면 "Duplicate column" 오류).
-- origin·return_to : 직접 고른 위치 JSON { name, addr, lat, lng, sidoCode, gugunCode, kind:"HOME", kakaoId }
-- return_mode : SAME(출발지로 돌아옴, 기본) · PLACE(return_to 로) · NONE(편도)
-- 귀가 교통편 : plan_transits 의 to_region_id 가 NULL 인 행 (계획당 하나, 서비스가 보장). 설계 : docs/CUSTOM_PLACES_PLAN.md 4절
-- =====================================================================
SET NAMES utf8mb4;
USE ssafy_trip;

ALTER TABLE plans
  ADD COLUMN origin      TEXT       NULL COMMENT '출발지 위치 (JSON)' AFTER day_starts,
  ADD COLUMN return_mode VARCHAR(5) NOT NULL DEFAULT 'SAME' COMMENT '귀가 SAME, PLACE, NONE' AFTER origin,
  ADD COLUMN return_to   TEXT       NULL COMMENT '귀가지 위치 (JSON, return_mode = PLACE)' AFTER return_mode;

ALTER TABLE plan_transits
  MODIFY to_region_id INT NULL COMMENT '도착 지역 블록 (NULL = 귀가 교통편)';
