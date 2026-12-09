-- =====================================================================
-- 31_rebrand_mohaji.sql : 서비스 이름 변경(EnjoyTrip -> 뭐하지) 공지 문구 갱신
-- 실행 : mysql -ussafy -p --default-character-set=utf8mb4 ssafy_trip < 31_rebrand_mohaji.sql
-- 조건부 UPDATE 라 여러 번 실행해도 안전하다.
-- =====================================================================
SET NAMES utf8mb4;
USE ssafy_trip;

UPDATE notices
SET title = REPLACE(REPLACE(title, 'EnjoyTrip 에', '뭐하지에'), 'EnjoyTrip', '뭐하지'),
    content = REPLACE(REPLACE(content, 'EnjoyTrip 에', '뭐하지에'), 'EnjoyTrip', '뭐하지')
WHERE title LIKE '%EnjoyTrip%'
   OR content LIKE '%EnjoyTrip%';
