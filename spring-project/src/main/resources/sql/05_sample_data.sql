-- =====================================================================
-- 05_sample_data.sql : 화면 확인용 샘플 데이터 (04_features.sql 적용 후 한 번만 실행)
-- 실행 : mysql -ussafy -pssafy --default-character-set=utf8mb4 ssafy_trip < 05_sample_data.sql
-- 테스트 계정 : ssafy/ssafy, traveler1/traveler1234, seaview/seaview1234 (USER) · admin/admin1234 (ADMIN)
-- =====================================================================
SET NAMES utf8mb4;
USE ssafy_trip;

-- 1) 회원
INSERT INTO members (user_id, user_name, user_pw, email_id, email_domain, sido_code, gugun_code) VALUES
('traveler1', '여행자1', SHA2('traveler1234', 256), 'traveler1', 'ssafy.com', 39, NULL),
('seaview',   '바다좋아', SHA2('seaview1234', 256),  'seaview',   'ssafy.com', 6,  NULL);

-- 2) 공유게시판 (6개, 마지막 글은 줄바꿈이 있는 긴 본문)
INSERT INTO boards (user_id, title, content, hit, created_at) VALUES
('traveler1', '제주 3박4일 렌트 없이 가능할까요?', '다음 달에 친구랑 제주 동쪽 위주로 다녀오려고 해요.\n운전을 못 해서 버스로만 다니려는데 성산·우도·세화 정도면 괜찮을까요?\n\n추천 동선 있으면 알려 주세요!', 231, NOW() - INTERVAL 1 DAY),
('seaview',   '부산 야경 코스 공유합니다', '광안대교 → 흰여울문화마을 → 송도 케이블카 순서로 돌았어요. 해 질 무렵에 출발하면 딱 좋아요.', 188, NOW() - INTERVAL 2 DAY),
('ssafy',     '강릉 커피거리 추천', '안목해변 커피거리에서 바다 보면서 마시는 커피가 최고예요. 주말 오후는 줄이 길어요.', 97, NOW() - INTERVAL 3 DAY),
('traveler1', '겨울 설악산 등산 장비 질문', '아이젠은 필수겠죠? 대청봉까지 가려면 어떤 장비가 더 필요한지 궁금해요.', 64, NOW() - INTERVAL 4 DAY),
('seaview',   '여수 밤바다 맛집 정리', '게장 백반, 갓김치 쌈밥, 낭만포차거리까지 다녀온 후기를 정리했어요.', 52, NOW() - INTERVAL 5 DAY),
('ssafy',     '서울 2박3일 일정 후기 (긴 글)', '첫째 날\n경복궁 → 북촌 한옥마을 → 광장시장 순서로 걸었어요.\n한복을 빌려 입으면 궁 입장이 무료라서 꼭 추천해요.\n\n둘째 날\n남산타워에 올라가서 야경을 봤어요. 케이블카는 줄이 길어서 걸어 올라갔어요.\n\n셋째 날\n성수동 카페거리를 돌고 서울숲에서 마무리했어요.\n\n교통은 지하철 1일권을 끊으면 가장 저렴했어요. 다음엔 한강 피크닉도 해 보고 싶어요.', 301, NOW() - INTERVAL 6 DAY);

-- 3) 댓글 (8개)
INSERT INTO comments (board_id, user_id, content, created_at)
SELECT b.board_id, 'seaview', '201번 버스 타면 동쪽 해안 다 돌 수 있어요!', NOW() - INTERVAL 20 HOUR FROM boards b WHERE b.title LIKE '제주 3박4일%';
INSERT INTO comments (board_id, user_id, content, created_at)
SELECT b.board_id, 'ssafy', '우도는 배 시간 꼭 확인하세요.', NOW() - INTERVAL 18 HOUR FROM boards b WHERE b.title LIKE '제주 3박4일%';
INSERT INTO comments (board_id, user_id, content, created_at)
SELECT b.board_id, 'traveler1', '사진 예쁘게 나오는 곳 알려 주셔서 고마워요.', NOW() - INTERVAL 40 HOUR FROM boards b WHERE b.title LIKE '부산 야경%';
INSERT INTO comments (board_id, user_id, content, created_at)
SELECT b.board_id, 'ssafy', '다음 달에 가려고 저장해 둘게요.', NOW() - INTERVAL 38 HOUR FROM boards b WHERE b.title LIKE '부산 야경%';
INSERT INTO comments (board_id, user_id, content, created_at)
SELECT b.board_id, 'traveler1', '저도 지난주에 다녀왔는데 정말 좋았어요.', NOW() - INTERVAL 60 HOUR FROM boards b WHERE b.title LIKE '강릉 커피%';
INSERT INTO comments (board_id, user_id, content, created_at)
SELECT b.board_id, 'seaview', '일정이 알차네요. 한복 대여는 어디서 하셨어요?', NOW() - INTERVAL 100 HOUR FROM boards b WHERE b.title LIKE '서울 2박3일%';
INSERT INTO comments (board_id, user_id, content, created_at)
SELECT b.board_id, 'traveler1', '지하철 1일권 정보 감사합니다!', NOW() - INTERVAL 90 HOUR FROM boards b WHERE b.title LIKE '서울 2박3일%';
INSERT INTO comments (board_id, user_id, content, created_at)
SELECT b.board_id, 'admin', '유용한 후기 감사합니다. 공지 게시판에도 소개해 드릴게요.', NOW() - INTERVAL 80 HOUR FROM boards b WHERE b.title LIKE '서울 2박3일%';

-- 4) 공지사항 (3개, 1개는 상단 고정)
INSERT INTO notices (user_id, title, content, pinned, hit, created_at) VALUES
('admin', '서비스 이용 안내', 'EnjoyTrip 에 오신 것을 환영해요!\n\n- 관광지는 지역·테마·이름으로 검색할 수 있어요.\n- 여행 계획은 로그인 후 만들고, 공개하면 다른 사람과 공유할 수 있어요.\n- 핫플레이스에는 다녀온 곳의 사진을 올려 주세요.', 1, 812, NOW() - INTERVAL 6 DAY),
('admin', '여행 계획 공유 기능이 열렸어요', '내 여행 계획을 공개로 바꾸면 링크 하나로 친구와 일정을 공유할 수 있어요.\n계획 목록의 "공개된 계획 둘러보기"에서 다른 여행자의 일정도 구경해 보세요.', 0, 245, NOW() - INTERVAL 3 DAY),
('admin', '겨울 시즌 충전소 정보 안내', '겨울에는 배터리 효율이 떨어져 충전이 더 자주 필요해요. 여행 전에 충전소 지도에서 경로 근처 충전소를 미리 확인해 두세요.', 0, 87, NOW() - INTERVAL 1 DAY);

-- 5) 여행 계획 (3개 : ssafy 공개 1·비공개 1, traveler1 공개 1) + 장소 (관광지 번호는 서브쿼리로 조회)
INSERT INTO plans (user_id, title, start_date, end_date, budget, memo, is_public) VALUES
('ssafy', '서울 3일 여행', CURDATE() + INTERVAL 26 DAY, CURDATE() + INTERVAL 28 DAY, 300000, '궁과 시장, 야경까지 알차게 도는 코스예요.', 1),
('ssafy', '제주 동쪽 한 바퀴', CURDATE() + INTERVAL 58 DAY, CURDATE() + INTERVAL 60 DAY, 500000, '렌터카 없이 버스로 다닐 계획이에요.', 0),
('traveler1', '부산 바다 1박 2일', CURDATE() - INTERVAL 50 DAY, CURDATE() - INTERVAL 49 DAY, 200000, '다녀온 코스를 공유해요.', 1);

INSERT INTO plan_items (plan_id, day_no, seq, attraction_no, visit_time, cost, memo) VALUES
((SELECT plan_id FROM plans WHERE title = '서울 3일 여행'), 1, 1, (SELECT no FROM attractions WHERE title = '경복궁' LIMIT 1), '09:00', 3000, '한복 대여하면 입장 무료'),
((SELECT plan_id FROM plans WHERE title = '서울 3일 여행'), 1, 2, (SELECT no FROM attractions WHERE title = '북촌한옥마을' LIMIT 1), '11:30', 0, NULL),
((SELECT plan_id FROM plans WHERE title = '서울 3일 여행'), 1, 3, (SELECT no FROM attractions WHERE title = '인사동' LIMIT 1), '14:00', 18000, '점심은 인사동에서'),
((SELECT plan_id FROM plans WHERE title = '서울 3일 여행'), 2, 1, (SELECT no FROM attractions WHERE title = '광장시장' LIMIT 1), '10:00', 15000, '빈대떡, 마약김밥'),
((SELECT plan_id FROM plans WHERE title = '서울 3일 여행'), 2, 2, (SELECT no FROM attractions WHERE title = '남산서울타워' LIMIT 1), '17:00', 16000, '야경 보기'),
((SELECT plan_id FROM plans WHERE title = '서울 3일 여행'), 3, 1, (SELECT no FROM attractions WHERE title LIKE '창덕궁과 후원%' ORDER BY no LIMIT 1), '10:00', 3000, NULL),
((SELECT plan_id FROM plans WHERE title = '서울 3일 여행'), 3, 2, (SELECT no FROM attractions WHERE title LIKE '인사동 고미술거리%' ORDER BY no LIMIT 1), '13:00', 10000, NULL);

INSERT INTO plan_items (plan_id, day_no, seq, attraction_no, visit_time, cost, memo) VALUES
((SELECT plan_id FROM plans WHERE title = '제주 동쪽 한 바퀴'), 1, 1, (SELECT no FROM attractions WHERE area_code = 39 AND title LIKE '성산일출봉%' ORDER BY no LIMIT 1), '07:30', 5000, '일출 시간 확인'),
((SELECT plan_id FROM plans WHERE title = '제주 동쪽 한 바퀴'), 1, 2, (SELECT no FROM attractions WHERE area_code = 39 AND title = '우도 산호해변(서빈백사)' ORDER BY no LIMIT 1), '10:30', 20000, '배 시간 확인'),
((SELECT plan_id FROM plans WHERE title = '제주 동쪽 한 바퀴'), 2, 1, (SELECT no FROM attractions WHERE area_code = 39 AND title LIKE '만장굴%' ORDER BY no LIMIT 1), '09:30', 4000, NULL),
((SELECT plan_id FROM plans WHERE title = '제주 동쪽 한 바퀴'), 2, 2, (SELECT no FROM attractions WHERE area_code = 39 AND title = '세화해변' ORDER BY no LIMIT 1), '14:00', 0, NULL),
((SELECT plan_id FROM plans WHERE title = '제주 동쪽 한 바퀴'), 3, 1, (SELECT no FROM attractions WHERE area_code = 39 AND title LIKE '성산일출봉%' ORDER BY no LIMIT 1), '08:00', 0, '마지막 날 한 번 더');

INSERT INTO plan_items (plan_id, day_no, seq, attraction_no, visit_time, cost, memo) VALUES
((SELECT plan_id FROM plans WHERE title = '부산 바다 1박 2일'), 1, 1, (SELECT no FROM attractions WHERE title = '해운대해수욕장' LIMIT 1), '10:00', 0, NULL),
((SELECT plan_id FROM plans WHERE title = '부산 바다 1박 2일'), 1, 2, (SELECT no FROM attractions WHERE title = '광안리해수욕장' LIMIT 1), '17:00', 30000, '야경이 예뻐요'),
((SELECT plan_id FROM plans WHERE title = '부산 바다 1박 2일'), 2, 1, (SELECT no FROM attractions WHERE title = '흰여울문화마을' ORDER BY no LIMIT 1), '10:00', 8000, NULL),
((SELECT plan_id FROM plans WHERE title = '부산 바다 1박 2일'), 2, 2, (SELECT no FROM attractions WHERE title = '해운대해수욕장' LIMIT 1), '15:00', 0, NULL);

-- 6) 핫플레이스 (6개) : 이미지는 static/sample/hotplaces 의 샘플 사진 (uploads 아님)
INSERT INTO hotplaces (user_id, title, content_type_id, visit_date, description, image_path, original_name, latitude, longitude, address, sido_code, created_at) VALUES
('ssafy',     '경복궁 돌담길 산책',     14, CURDATE() - INTERVAL 12 DAY, '한복을 입고 돌담길을 따라 걸었어요.\n오전 일찍 가면 사람이 적어서 사진 찍기 좋아요.', '/sample/hotplaces/hp1.jpg', 'hp1.jpg', 37.578822, 126.976993, '서울특별시 종로구 사직로 161', 1, NOW() - INTERVAL 11 DAY),
('traveler1', '해운대 아침 바다',        12, CURDATE() - INTERVAL 30 DAY, '해가 뜨기 전에 나가서 모래사장을 한 바퀴 걸었어요.', '/sample/hotplaces/hp2.jpg', 'hp2.jpg', 35.159124, 129.160308, '부산광역시 해운대구 해운대해변로 264', 6, NOW() - INTERVAL 29 DAY),
('seaview',   '광안대교 야경 포인트',   15, CURDATE() - INTERVAL 20 DAY, '불꽃 축제 기간에 다녀왔어요. 일찍 자리를 잡아야 해요.', '/sample/hotplaces/hp3.jpg', 'hp3.jpg', 35.153813, 129.118548, '부산광역시 수영구 광안해변로 219', 6, NOW() - INTERVAL 19 DAY),
('ssafy',     '협재 에메랄드빛 바다',   12, CURDATE() - INTERVAL 45 DAY, '물이 정말 맑아서 발만 담가도 기분이 좋았어요.', '/sample/hotplaces/hp4.jpg', 'hp4.jpg', 33.393776, 126.239442, '제주특별자치도 제주시 한림읍 한림로 329-10', 39, NOW() - INTERVAL 44 DAY),
('traveler1', '안목 커피거리',           39, CURDATE() - INTERVAL 8 DAY,  '바다를 보면서 마시는 커피가 최고예요.\n주말 오후엔 줄이 길어요.', '/sample/hotplaces/hp5.jpg', 'hp5.jpg', 37.772651, 128.947350, '강원특별자치도 강릉시 창해로14번길 20-1', 32, NOW() - INTERVAL 7 DAY),
('seaview',   '남산타워 노을 시간',     12, CURDATE() - INTERVAL 3 DAY,  '해 질 무렵 올라가면 노을과 야경을 한 번에 볼 수 있어요.', '/sample/hotplaces/hp6.jpg', 'hp6.jpg', 37.551109, 126.987898, '서울특별시 용산구 남산공원길 105', 1, NOW() - INTERVAL 2 DAY);

INSERT INTO hotplace_likes (hotplace_id, user_id)
SELECT h.hotplace_id, l.user_id FROM hotplaces h JOIN (
  SELECT '경복궁 돌담길 산책' t, 'traveler1' user_id UNION ALL SELECT '경복궁 돌담길 산책', 'seaview' UNION ALL SELECT '경복궁 돌담길 산책', 'admin'
  UNION ALL SELECT '해운대 아침 바다', 'ssafy' UNION ALL SELECT '해운대 아침 바다', 'seaview'
  UNION ALL SELECT '광안대교 야경 포인트', 'ssafy'
  UNION ALL SELECT '협재 에메랄드빛 바다', 'traveler1'
  UNION ALL SELECT '남산타워 노을 시간', 'ssafy' UNION ALL SELECT '남산타워 노을 시간', 'traveler1'
) l ON l.t = h.title;
UPDATE hotplaces h SET like_count = (SELECT COUNT(*) FROM hotplace_likes l WHERE l.hotplace_id = h.hotplace_id);
