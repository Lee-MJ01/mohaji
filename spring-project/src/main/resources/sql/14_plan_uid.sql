-- =====================================================================
-- 14_plan_uid.sql : 지역 블록·장소의 안정 ID (여행방 계획안 공동 편집 준비, docs/ROOM_PLAN_OPS.md)
-- 실행 : mysql -ussafy -pssafy --default-character-set=utf8mb4 ssafy_trip < 14_plan_uid.sql
-- 13_trip_room.sql 다음에 한 번만 실행한다 (컬럼 추가는 다시 실행하면 "Duplicate column" 오류).
-- 계획을 저장할 때마다 item_id·region_id 는 새 번호가 되지만 uid 는 그대로 유지된다 (공동 편집 op 는 uid 로 위치를 가리킨다).
-- 화면이 만든 uid 를 그대로 저장하고, 없으면 서버가 UUID 를 만든다. 기존 행은 여기서 UUID() 로 채운다.
-- =====================================================================
SET NAMES utf8mb4;
USE ssafy_trip;

ALTER TABLE plan_regions ADD COLUMN uid CHAR(36) NULL COMMENT '블록 안정 ID (UUID)' AFTER region_id;
ALTER TABLE plan_items   ADD COLUMN uid CHAR(36) NULL COMMENT '장소 안정 ID (UUID)' AFTER item_id;

UPDATE plan_regions SET uid = UUID() WHERE uid IS NULL;
UPDATE plan_items   SET uid = UUID() WHERE uid IS NULL;

ALTER TABLE plan_regions MODIFY uid CHAR(36) NOT NULL COMMENT '블록 안정 ID (UUID)',
  ADD UNIQUE INDEX plan_regions_uid_uq (plan_id, uid);
ALTER TABLE plan_items MODIFY uid CHAR(36) NOT NULL COMMENT '장소 안정 ID (UUID)',
  ADD UNIQUE INDEX plan_items_uid_uq (plan_id, uid);
