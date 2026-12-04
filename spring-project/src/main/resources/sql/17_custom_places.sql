-- =====================================================================
-- 17_custom_places.sql : 직접 고른 위치 (카카오 장소 검색·지도 찍기, 로드맵 3-1)
-- 실행 : mysql -ussafy -pssafy --default-character-set=utf8mb4 ssafy_trip < 17_custom_places.sql
-- 16_day_plan.sql 뒤에 한 번만 실행한다 (컬럼 추가는 다시 실행하면 "Duplicate column" 오류).
-- 계획 장소 한 줄은 관광지(attraction_no) 또는 직접 고른 위치(place_*) 둘 중 하나다.
-- place_sido·place_gugun 은 관광지와 같은 코드 체계(sidos·guguns) — 지역 블록 계산용. 설계 : docs/CUSTOM_PLACES_PLAN.md
-- =====================================================================
SET NAMES utf8mb4;
USE ssafy_trip;

ALTER TABLE plan_items
  MODIFY attraction_no INT NULL COMMENT '관광지 (직접 고른 위치면 NULL)',
  ADD COLUMN place_name  VARCHAR(100) NULL COMMENT '직접 고른 위치 이름' AFTER attraction_no,
  ADD COLUMN place_addr  VARCHAR(200) NULL COMMENT '주소' AFTER place_name,
  ADD COLUMN place_lat   DOUBLE       NULL AFTER place_addr,
  ADD COLUMN place_lng   DOUBLE       NULL AFTER place_lat,
  ADD COLUMN place_sido  INT          NULL COMMENT '시도 코드 (sidos)' AFTER place_lng,
  ADD COLUMN place_gugun INT          NULL COMMENT '구군 코드 (guguns), 시 단위 지역이면 NULL' AFTER place_sido,
  ADD COLUMN place_kind  VARCHAR(10)  NULL COMMENT 'PLACE, HOTEL' AFTER place_gugun,
  ADD COLUMN kakao_id    VARCHAR(20)  NULL COMMENT '카카오 장소 ID (지도에서 찍었으면 NULL)' AFTER place_kind,
  ADD CONSTRAINT plan_items_place_ck CHECK (
    (attraction_no IS NOT NULL AND place_name IS NULL) OR
    (attraction_no IS NULL AND place_name IS NOT NULL AND place_lat IS NOT NULL AND place_lng IS NOT NULL AND place_sido IS NOT NULL));
