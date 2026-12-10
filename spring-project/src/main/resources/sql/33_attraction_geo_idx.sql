-- =====================================================================
-- 33_attraction_geo_idx.sql : 관광지 지도 범위 조회용 위도·경도 인덱스
-- 실행 : mysql -ussafy -pssafy --default-character-set=utf8mb4 ssafy_trip < 33_attraction_geo_idx.sql
-- 이미 인덱스가 있으면 건너뛰므로 여러 번 실행해도 안전하다.
-- =====================================================================
SET NAMES utf8mb4;
USE ssafy_trip;

SET @has_idx = (SELECT COUNT(*) FROM information_schema.statistics
                WHERE table_schema = DATABASE() AND table_name = 'attractions'
                  AND index_name = 'attractions_geo_idx');
SET @ddl = IF(@has_idx = 0,
              'CREATE INDEX attractions_geo_idx ON attractions (latitude, longitude)',
              'SELECT ''attractions_geo_idx 이미 있음''');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
