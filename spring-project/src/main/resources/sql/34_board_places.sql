-- =====================================================================
-- 34_board_places.sql : 게시판 글에 장소 태그와 별점 달기 (장소 후기)
--   - boards.rating      : 별점 1~5 (장소 태그가 있는 글에서만 의미, 없으면 NULL)
--   - board_places       : 글 ↔ 관광지 태그 (글 하나에 최대 5곳은 서비스에서 지킨다)
-- 실행 : mysql -ussafy -pssafy --default-character-set=utf8mb4 ssafy_trip < 34_board_places.sql
-- 컬럼·테이블이 이미 있으면 건너뛰므로 여러 번 실행해도 안전하다. (04, 05, 07 이후)
-- =====================================================================
SET NAMES utf8mb4;
USE ssafy_trip;

SET @has_rating = (SELECT COUNT(*) FROM information_schema.columns
                   WHERE table_schema = DATABASE() AND table_name = 'boards' AND column_name = 'rating');
SET @ddl = IF(@has_rating = 0,
              'ALTER TABLE boards ADD COLUMN rating TINYINT NULL COMMENT ''별점 1~5 (장소 후기)'' AFTER content',
              'SELECT ''boards.rating 이미 있음''');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

CREATE TABLE IF NOT EXISTS board_places (
  board_id       INT NOT NULL,
  attraction_no  INT NOT NULL,
  PRIMARY KEY (board_id, attraction_no),
  INDEX board_places_attraction_idx (attraction_no),
  CONSTRAINT board_places_board_fk      FOREIGN KEY (board_id)      REFERENCES boards(board_id)  ON DELETE CASCADE,
  CONSTRAINT board_places_attraction_fk FOREIGN KEY (attraction_no) REFERENCES attractions(no)   ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT '게시글에 태그한 관광지 (장소 후기)';
