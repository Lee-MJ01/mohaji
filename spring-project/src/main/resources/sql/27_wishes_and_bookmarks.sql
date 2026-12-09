-- =====================================================================
-- 27_wishes_and_bookmarks.sql : D8 여행방 카카오 장소 찜 확장 + F7 개인 찜 폴더
-- 실행 : mysql -ussafy -p --default-character-set=utf8mb4 ssafy_trip < 27_wishes_and_bookmarks.sql
-- information_schema 검사 및 CREATE TABLE IF NOT EXISTS 로 다시 실행해도 안전하다.
-- 여행방 찜(room_wishes)과 개인 찜(bookmarks)은 같은 장소 표현
-- (attraction_no / kakao_place_id + place_name·addr·lat·lng·sido·gugun·kind)을 사용한다.
-- =====================================================================
SET NAMES utf8mb4;
USE ssafy_trip;

-- 1) room_wishes.attraction_no NULL 허용 (카카오 장소 찜 지원)
ALTER TABLE room_wishes
  MODIFY attraction_no INT NULL COMMENT '찜한 관광지 (attractions.no, 카카오 장소면 NULL)';

SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'room_wishes' AND COLUMN_NAME = 'kakao_place_id'),
  'DO 0', 'ALTER TABLE room_wishes ADD COLUMN kakao_place_id VARCHAR(30) NULL COMMENT ''카카오 장소 ID (관광지면 NULL)'' AFTER attraction_no');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'room_wishes' AND COLUMN_NAME = 'place_name'),
  'DO 0', 'ALTER TABLE room_wishes ADD COLUMN place_name VARCHAR(100) NULL COMMENT ''카카오 장소 이름'' AFTER kakao_place_id');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'room_wishes' AND COLUMN_NAME = 'place_addr'),
  'DO 0', 'ALTER TABLE room_wishes ADD COLUMN place_addr VARCHAR(200) NULL COMMENT ''카카오 장소 주소'' AFTER place_name');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'room_wishes' AND COLUMN_NAME = 'place_lat'),
  'DO 0', 'ALTER TABLE room_wishes ADD COLUMN place_lat DOUBLE NULL COMMENT ''위도'' AFTER place_addr');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'room_wishes' AND COLUMN_NAME = 'place_lng'),
  'DO 0', 'ALTER TABLE room_wishes ADD COLUMN place_lng DOUBLE NULL COMMENT ''경도'' AFTER place_lat');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'room_wishes' AND COLUMN_NAME = 'place_sido'),
  'DO 0', 'ALTER TABLE room_wishes ADD COLUMN place_sido INT NULL COMMENT ''시도 코드'' AFTER place_lng');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'room_wishes' AND COLUMN_NAME = 'place_gugun'),
  'DO 0', 'ALTER TABLE room_wishes ADD COLUMN place_gugun INT NULL COMMENT ''구군 코드'' AFTER place_sido');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'room_wishes' AND COLUMN_NAME = 'place_kind'),
  'DO 0', 'ALTER TABLE room_wishes ADD COLUMN place_kind VARCHAR(10) NULL COMMENT ''PLACE, HOTEL'' AFTER place_gugun');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'room_wishes' AND INDEX_NAME = 'room_wishes_kakao_uk'),
  'DO 0', 'ALTER TABLE room_wishes ADD UNIQUE KEY room_wishes_kakao_uk (room_id, kakao_place_id)');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.TABLE_CONSTRAINTS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'room_wishes' AND CONSTRAINT_NAME = 'room_wishes_place_ck'),
  'DO 0', 'ALTER TABLE room_wishes ADD CONSTRAINT room_wishes_place_ck CHECK (attraction_no IS NOT NULL OR (kakao_place_id IS NOT NULL AND place_name IS NOT NULL))');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 2) F7 개인 찜 폴더
CREATE TABLE IF NOT EXISTS bookmark_folders (
  folder_id  INT         AUTO_INCREMENT PRIMARY KEY,
  user_id    VARCHAR(20) NOT NULL,
  name       VARCHAR(40) NOT NULL COMMENT '폴더 이름',
  is_default TINYINT(1)  NOT NULL DEFAULT 0 COMMENT '기본 찜 폴더 여부',
  created_at DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uq_bookmark_folder_name (user_id, name),
  INDEX idx_bookmark_folders_user (user_id, is_default DESC, folder_id),
  CONSTRAINT fk_bookmark_folders_user FOREIGN KEY (user_id) REFERENCES members(user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT '개인 찜 폴더';

-- 3) F7 개인 찜 항목 (관광지 · 핫플 · 카카오 장소 공통 표현)
CREATE TABLE IF NOT EXISTS bookmarks (
  bookmark_id    INT          AUTO_INCREMENT PRIMARY KEY,
  folder_id      INT          NOT NULL,
  user_id        VARCHAR(20)  NOT NULL,
  target_type    VARCHAR(12)  NOT NULL COMMENT 'ATTRACTION, HOTPLACE, KAKAO',
  attraction_no  INT          NULL COMMENT '관광지 번호 (attractions.no)',
  hotplace_id    INT          NULL COMMENT '핫플레이스 번호 (hotplaces.hotplace_id)',
  kakao_place_id VARCHAR(30)  NULL COMMENT '카카오 장소 ID',
  place_name     VARCHAR(100) NULL COMMENT '카카오 장소 이름',
  place_addr     VARCHAR(200) NULL COMMENT '카카오 장소 주소',
  place_lat      DOUBLE       NULL COMMENT '위도',
  place_lng      DOUBLE       NULL COMMENT '경도',
  place_sido     INT          NULL COMMENT '시도 코드',
  place_gugun    INT          NULL COMMENT '구군 코드',
  place_kind     VARCHAR(10)  NULL COMMENT 'PLACE, HOTEL',
  memo           VARCHAR(100) NULL COMMENT '메모',
  created_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uq_bm_folder_attr (folder_id, attraction_no),
  UNIQUE KEY uq_bm_folder_hot (folder_id, hotplace_id),
  UNIQUE KEY uq_bm_folder_kakao (folder_id, kakao_place_id),
  INDEX idx_bookmarks_user (user_id, folder_id, bookmark_id DESC),
  CONSTRAINT fk_bookmarks_folder FOREIGN KEY (folder_id) REFERENCES bookmark_folders(folder_id) ON DELETE CASCADE,
  CONSTRAINT fk_bookmarks_user FOREIGN KEY (user_id) REFERENCES members(user_id) ON DELETE CASCADE,
  CONSTRAINT fk_bookmarks_attraction FOREIGN KEY (attraction_no) REFERENCES attractions(no) ON DELETE CASCADE,
  CONSTRAINT fk_bookmarks_hotplace FOREIGN KEY (hotplace_id) REFERENCES hotplaces(hotplace_id) ON DELETE CASCADE,
  CONSTRAINT ck_bookmarks_target CHECK (
    (target_type = 'ATTRACTION' AND attraction_no IS NOT NULL) OR
    (target_type = 'HOTPLACE' AND hotplace_id IS NOT NULL) OR
    (target_type = 'KAKAO' AND kakao_place_id IS NOT NULL AND place_name IS NOT NULL)
  )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT '개인 찜 장소';
