-- =====================================================================
-- 24_route_cache.sql : 한 번 받은 길찾기 경로를 DB 에 저장 (편집·보기·예시 계획 어디서나 같은 경로선)
-- 실행 : mysql -ussafy -pssafy --default-character-set=utf8mb4 ssafy_trip < 24_route_cache.sql
-- 다시 실행해도 괜찮다 (CREATE TABLE IF NOT EXISTS).
-- cache_key = 수단:출발 위도,경도>도착 위도,경도 (소수 5자리) / body = 경로 JSON (RouteLeg)
-- 카카오가 경로를 준 구간만 저장한다. 실패·추정값·"경로 없음"은 저장하지 않는다.
-- =====================================================================
SET NAMES utf8mb4;
USE ssafy_trip;

CREATE TABLE IF NOT EXISTS route_cache (
  cache_key  VARCHAR(100) NOT NULL PRIMARY KEY,
  body       MEDIUMTEXT   NOT NULL COMMENT '경로 JSON (수단·시간·거리·요금·경로선)',
  created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT '길찾기 구간 경로 저장';
