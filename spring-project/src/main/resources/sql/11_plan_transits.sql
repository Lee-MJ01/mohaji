-- =====================================================================
-- 11_plan_transits.sql : 지역 블록 사이 교통편 + 일정(하루 시작 시각·체류 시간) (로드맵 2 — 길 최적화 ④)
-- 실행 : mysql -ussafy -pssafy --default-character-set=utf8mb4 ssafy_trip < 11_plan_transits.sql
-- 10_plan_regions.sql 다음에 한 번만 실행한다 (plan_regions 를 참조한다).
-- 교통편은 "도착하는" 지역 블록에 붙는다. 시간표는 바뀌므로 고른 시점의 값을 그대로 저장(스냅샷)한다.
-- from_key·to_key 는 고를 때의 출발·도착 지역 키 : 블록 순서가 바뀌어 맞지 않으면 화면에 "다시 선택 필요"
-- =====================================================================
SET NAMES utf8mb4;
USE ssafy_trip;

CREATE TABLE IF NOT EXISTS plan_transits (
  transit_id   INT AUTO_INCREMENT PRIMARY KEY,
  plan_id      INT          NOT NULL,
  to_region_id INT          NOT NULL COMMENT '도착 지역 블록',
  mode         VARCHAR(10)  NOT NULL COMMENT 'TRAIN, EXPRESS, INTERCITY, AIR, CAR, TRANSIT',
  from_key     VARCHAR(20)  NULL     COMMENT '고를 때의 출발 지역 키 (시도 또는 시도-구군)',
  to_key       VARCHAR(20)  NULL     COMMENT '고를 때의 도착 지역 키',
  from_id      VARCHAR(30)  NULL     COMMENT '출발 역·터미널·공항 ID (TAGO)',
  from_name    VARCHAR(50)  NULL,
  to_id        VARCHAR(30)  NULL,
  to_name      VARCHAR(50)  NULL,
  carrier      VARCHAR(50)  NULL     COMMENT '열차 등급·버스 등급·항공사',
  vehicle_no   VARCHAR(30)  NULL     COMMENT '열차 번호·편명',
  dep_time     DATETIME     NULL,
  arr_time     DATETIME     NULL,
  minutes      INT          NULL     COMMENT '소요 시간(분)',
  fare         INT          NULL     COMMENT '요금(원, 1인)',
  from_lat     DOUBLE       NULL     COMMENT '출발 역 좌표 (카카오 키워드 검색) — 역까지 가는 길 계산',
  from_lng     DOUBLE       NULL,
  to_lat       DOUBLE       NULL,
  to_lng       DOUBLE       NULL,
  UNIQUE INDEX plan_transits_to_uq (to_region_id),
  CONSTRAINT plan_transits_plan_fk FOREIGN KEY (plan_id) REFERENCES plans(plan_id) ON DELETE CASCADE,
  CONSTRAINT plan_transits_region_fk FOREIGN KEY (to_region_id) REFERENCES plan_regions(region_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT '여행 계획 지역 사이 교통편';

-- 일정 : 하루 시작 시각, 장소별 머무는 시간(분, NULL = 유형별 기본값)
ALTER TABLE plans
  ADD COLUMN day_start TIME NOT NULL DEFAULT '09:00:00' COMMENT '하루 일정 시작 시각' AFTER auto_walk;
ALTER TABLE plan_items
  ADD COLUMN stay_minutes INT NULL COMMENT '머무는 시간(분), NULL = 장소 유형별 기본값' AFTER visit_time;
