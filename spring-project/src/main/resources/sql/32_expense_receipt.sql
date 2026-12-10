-- =====================================================================
-- 32_expense_receipt.sql : 여행방 지출에 영수증 사진 경로 추가
-- 실행 : mysql -ussafy -p --default-character-set=utf8mb4 ssafy_trip < 32_expense_receipt.sql
-- information_schema 검사로 다시 실행해도 안전하다.
-- =====================================================================
SET NAMES utf8mb4;
USE ssafy_trip;

SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'room_expenses' AND COLUMN_NAME = 'receipt_path'),
  'DO 0', 'ALTER TABLE room_expenses ADD COLUMN receipt_path VARCHAR(255) NULL COMMENT ''영수증 사진 웹 경로(/uploads/receipts/...)'' AFTER memo');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
