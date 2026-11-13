-- =====================================================
-- [선택] DB 계정 생성 (root 로 실행)
-- 이미 ssafy / ssafy 계정이 있으면 실행하지 않아도 됩니다.
-- =====================================================
CREATE USER IF NOT EXISTS 'ssafy'@'localhost' IDENTIFIED BY 'ssafy';
GRANT ALL PRIVILEGES ON `ssafy_trip`.* TO 'ssafy'@'localhost';
FLUSH PRIVILEGES;
