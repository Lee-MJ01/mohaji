-- 21_return_leg.sql 뒤에 실행 (원래 21번이었으나 팀원 21번과 겹쳐 22번으로 바꿈). 기존 기록은 2026-12-09 전의 보관 기간 안에서 다시 채운다.
SET NAMES utf8mb4;
USE ssafy_trip;

CREATE TABLE IF NOT EXISTS plan_likes (
  plan_id    INT          NOT NULL,
  user_id    VARCHAR(20)  COLLATE utf8mb4_0900_ai_ci NOT NULL,
  created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (plan_id, user_id),
  INDEX plan_likes_user_idx (user_id),
  CONSTRAINT plan_likes_plan_fk FOREIGN KEY (plan_id) REFERENCES plans(plan_id) ON DELETE CASCADE,
  CONSTRAINT plan_likes_member_fk FOREIGN KEY (user_id) REFERENCES members(user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT '여행 계획 좋아요';

CREATE TABLE IF NOT EXISTS region_interest_logs (
  log_id     BIGINT AUTO_INCREMENT PRIMARY KEY,
  sido_code  INT          NOT NULL,
  gugun_code INT          NULL,
  source     VARCHAR(10)  NOT NULL COMMENT 'PLAN, AI, SEARCH, VIEW',
  created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX region_interest_time_idx (created_at, sido_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT '지역 관심 기록 (인기 지역 집계, 90일 보관)';

SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'plans' AND COLUMN_NAME = 'like_count'),
  'DO 0', 'ALTER TABLE plans ADD COLUMN like_count INT NOT NULL DEFAULT 0');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'plans' AND COLUMN_NAME = 'featured'),
  'DO 0', 'ALTER TABLE plans ADD COLUMN featured TINYINT(1) NOT NULL DEFAULT 0 COMMENT ''운영자 추천''');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'plans' AND COLUMN_NAME = 'featured_note'),
  'DO 0', 'ALTER TABLE plans ADD COLUMN featured_note VARCHAR(100) NULL COMMENT ''추천 한 줄''');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

START TRANSACTION;
DELETE FROM region_interest_logs WHERE source IN ('PLAN', 'AI') AND created_at < '2026-12-09';

-- 같은 계획에 같은 시도가 여러 번 나오면 한 건만 채운다.
INSERT INTO region_interest_logs (sido_code, gugun_code, source, created_at)
SELECT r.sido_code, MIN(r.gugun_code), 'PLAN', p.created_at
FROM plan_regions r JOIN plans p ON p.plan_id = r.plan_id
WHERE p.created_at < '2026-12-09' AND p.created_at >= CURRENT_TIMESTAMP - INTERVAL 90 DAY
GROUP BY p.plan_id, r.sido_code, p.created_at;

INSERT INTO region_interest_logs (sido_code, gugun_code, source, created_at)
SELECT draft.sido_code, draft.gugun_code, 'AI', draft.created_at
FROM (
  SELECT CAST(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(body, '$.region.sidoCode')), 'null') AS SIGNED) AS sido_code,
         CAST(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(body, '$.region.gugunCode')), 'null') AS SIGNED) AS gugun_code,
         created_at
  FROM ai_itinerary_drafts
  WHERE created_at < '2026-12-09' AND created_at >= CURRENT_TIMESTAMP - INTERVAL 90 DAY
) draft
WHERE draft.sido_code IS NOT NULL;
COMMIT;
