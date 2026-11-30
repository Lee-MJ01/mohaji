-- =====================================================================
-- 10_plan_regions.sql : 여행 계획 지역 블록 (로드맵 2 — 길 최적화 ①)
-- 실행 : mysql -ussafy -pssafy --default-character-set=utf8mb4 ssafy_trip < 10_plan_regions.sql
-- 00 ~ 09 다음에 한 번만 실행한다 (컬럼 추가는 다시 실행하면 "Duplicate column" 오류).
-- 기존 계획은 이관하지 않는다 : region_id 가 없으면 서버가 같은 Day 안 연속한 같은 지역 장소를 묶어 보여 주고,
-- 에디터에서 저장하면 블록으로 저장된다.
-- =====================================================================
SET NAMES utf8mb4;
USE ssafy_trip;

-- 계획 기본 이동 수단 + "가까우면 도보" 규칙
ALTER TABLE plans
  ADD COLUMN default_mode VARCHAR(10) NOT NULL DEFAULT 'TRANSIT' COMMENT '기본 이동 수단 CAR, TRANSIT, WALK' AFTER is_public,
  ADD COLUMN auto_walk    TINYINT(1)  NOT NULL DEFAULT 1         COMMENT '가까운 구간(800m 이하)은 도보' AFTER default_mode;

-- 지역 블록 : 특별·광역시·세종(시도코드 1~8)은 시 단위(gugun_code NULL), 도(31~39)는 시·군 단위
CREATE TABLE IF NOT EXISTS plan_regions (
  region_id  INT AUTO_INCREMENT PRIMARY KEY,
  plan_id    INT         NOT NULL,
  day_no     INT         NOT NULL,
  seq        INT         NOT NULL COMMENT 'Day 안 블록 순서',
  sido_code  INT         NOT NULL,
  gugun_code INT         NULL     COMMENT '시 단위 지역이면 NULL',
  mode       VARCHAR(10) NULL     COMMENT '블록 이동 수단, NULL = 계획 기본값',
  UNIQUE INDEX plan_regions_order_uq (plan_id, day_no, seq),
  CONSTRAINT plan_regions_plan_fk FOREIGN KEY (plan_id) REFERENCES plans(plan_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT '여행 계획 지역 블록';

ALTER TABLE plan_items
  ADD COLUMN region_id INT         NULL COMMENT '지역 블록' AFTER plan_id,
  ADD COLUMN pinned    TINYINT(1)  NOT NULL DEFAULT 0 COMMENT '순서 최적화 때 제자리 고정' AFTER memo,
  ADD COLUMN leg_mode  VARCHAR(10) NULL COMMENT '앞 장소 → 이 장소 이동 수단, NULL = 블록 상속' AFTER pinned,
  ADD CONSTRAINT plan_items_region_fk FOREIGN KEY (region_id) REFERENCES plan_regions(region_id) ON DELETE CASCADE;
