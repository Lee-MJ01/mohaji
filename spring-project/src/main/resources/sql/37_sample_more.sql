-- 37_sample_more.sql · 화면 확인용 여행 계획, 커뮤니티, 여행방 샘플
-- 00~36을 적용한 ssafy_trip에서 새 연결로 실행한다. 오류가 나면 중단하고 연결을 닫는다.
SET NAMES utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE ssafy_trip;

DROP TEMPORARY TABLE IF EXISTS tmp_u3_lock, tmp_u3_people, tmp_u3_stops, tmp_u3_plans,
    tmp_u3_plan_days, tmp_u3_rooms, tmp_u3_reactions, tmp_u3_hotplaces, tmp_u3_posts, tmp_u3_questions,
    tmp_u3_interest;

-- 동시 실행을 직렬화한다. 잠금을 얻지 못하면 삽입 전에 오류가 난다.
CREATE TEMPORARY TABLE tmp_u3_lock (acquired INT NOT NULL) ENGINE=InnoDB;
INSERT INTO tmp_u3_lock VALUES (NULLIF(GET_LOCK('ssafy_trip.37_sample_more', 30), 0));

START TRANSACTION;
SET @u3_now = NOW(), @u3_today = CURDATE();

-- 회원 번호 0은 기존 시연 계정이다.
CREATE TEMPORARY TABLE tmp_u3_people (
    person_no INT PRIMARY KEY,
    user_id VARCHAR(20) NOT NULL UNIQUE,
    user_name VARCHAR(30) NOT NULL,
    sido_code INT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO tmp_u3_people VALUES
(0, 'ssafy', '', NULL),
(1, 'jettywalk', '부두산책', 2),
(2, 'postpencil', '엽서연필', 1),
(3, 'pinestep', '솔숲두걸음', 32),
(4, 'puddleday', '물웅덩이', 7),
(5, 'archhunter', '아치수집가', 35),
(6, 'windowseat', '창가자리', 6),
(7, 'spinetrip', '책등여행', 37),
(8, 'cloudroom', '구름한칸', 33);

INSERT INTO members (user_id, user_name, user_pw, email_id, email_domain, sido_code, join_date)
SELECT p.user_id, p.user_name, SHA2('sample1234', 256), p.user_id, 'ssafy.com', s.sido_code,
       @u3_now - INTERVAL 60 DAY
FROM tmp_u3_people p
JOIN sidos s ON s.sido_code = p.sido_code
LEFT JOIN members m ON m.user_id = p.user_id OR (m.email_id = p.user_id AND m.email_domain = 'ssafy.com')
WHERE p.person_no > 0 AND m.user_id IS NULL
ORDER BY p.person_no;

-- 다른 회원과 아이디가 겹친 경우 시연 콘텐츠의 작성자에서 제외한다.
DELETE p FROM tmp_u3_people p
LEFT JOIN members m ON m.user_id = p.user_id AND m.role = 'USER'
    AND (p.person_no = 0 OR (m.email_id = p.user_id AND m.email_domain = 'ssafy.com'))
WHERE m.user_id IS NULL;

-- 하루 동선별 관광지와 시연 예산. 관광지 번호는 제목과 시도 코드로 찾는다.
CREATE TEMPORARY TABLE tmp_u3_stops (
    route_key VARCHAR(24) NOT NULL,
    seq INT NOT NULL,
    area_code INT NOT NULL,
    title VARCHAR(500) NOT NULL,
    visit_time TIME NOT NULL,
    stay_minutes INT NOT NULL,
    cost INT NOT NULL,
    memo VARCHAR(300) NOT NULL,
    attraction_no INT NULL,
    PRIMARY KEY (route_key, seq)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO tmp_u3_stops (route_key, seq, area_code, title, visit_time, stay_minutes, cost, memo) VALUES
-- seoul_palace
('seoul_palace', 1, 1, '광화문광장', '09:30', 35, 0, '광장부터 시작해서 궁 쪽으로 걸어가요.'),
('seoul_palace', 2, 1, '경복궁', '10:30', 95, 5000, '전각을 전부 돌기보다 보고 싶은 곳 두세 군데만.'),
('seoul_palace', 3, 1, '북촌문화센터', '13:40', 35, 0, '점심 뒤에 북촌 주민 안내문부터 읽기.'),
('seoul_palace', 4, 1, '북촌한옥마을 감고당길', '15:00', 45, 0, '사람이 몰리면 골목에서 잠깐만 머물어요.'),
-- seoul_namsan
('seoul_namsan', 1, 1, '남산골한옥마을', '10:00', 60, 0, '한옥 마당을 둘러보고 시작해요.'),
('seoul_namsan', 2, 1, '남산예장공원', '11:40', 35, 0, '벤치가 보이면 물 마시고 한숨 돌리기.'),
('seoul_namsan', 3, 1, '남산순환나들길', '13:50', 55, 0, '오르막에서는 일행 속도에 맞춰 걸어요.'),
('seoul_namsan', 4, 1, '남산서울타워', '15:50', 60, 20000, '전망 관람을 할 때만 쓸 여유 예산.'),
-- seoul_east
('seoul_east', 1, 1, '서울 운현궁', '10:00', 50, 0, '대문에서 마당으로 이어지는 길을 천천히 봐요.'),
('seoul_east', 2, 1, '창덕궁과 후원 [유네스코 세계유산]', '11:25', 85, 10000, '후원까지 볼지는 예약 가능 여부를 보고 결정.'),
('seoul_east', 3, 1, '창경궁', '14:00', 60, 5000, '날씨가 좋으면 연못 쪽도 둘러봐요.'),
('seoul_east', 4, 1, '종묘광장공원', '16:00', 30, 0, '마지막은 앉아서 오늘 찍은 사진 고르기.'),
-- incheon_port
('incheon_port', 1, 2, '인천 차이나타운', '10:10', 50, 0, '붉은 간판 골목을 한 바퀴 돌아요.'),
('incheon_port', 2, 2, '인천개항장 근대건축전시관', '11:20', 50, 5000, '지도에서 옛 거리 이름을 찾아보기.'),
('incheon_port', 3, 2, '자유공원(인천)', '13:40', 55, 0, '계단이 부담스러우면 완만한 길로 올라가요.'),
('incheon_port', 4, 2, '상상플랫폼', '15:30', 50, 10000, '전시를 못 보더라도 부두 쪽 바람 쐬고 오기.'),
-- incheon_songdo
('incheon_songdo', 1, 2, '국립세계문자박물관', '10:00', 80, 0, '글자 모양 마음에 드는 것 하나씩 고르기.'),
('incheon_songdo', 2, 2, '트라이볼', '11:50', 35, 0, '건물 바깥에서 물에 비친 모양 보기.'),
('incheon_songdo', 3, 2, '송도 한옥마을', '13:30', 40, 0, '공원에서 한옥 쪽으로 천천히 건너가요.'),
('incheon_songdo', 4, 2, '송도 센트럴파크', '15:00', 70, 0, '긴 산책은 날씨와 체력 보고 결정.'),
-- incheon_wolmi
('incheon_wolmi', 1, 2, '한국이민사박물관', '10:30', 65, 0, '사진과 편지 자료부터 보려고요.'),
('incheon_wolmi', 2, 2, '월미공원', '12:10', 50, 0, '나무 그늘에서 점심 장소를 같이 정하기.'),
('incheon_wolmi', 3, 2, '월미공원 월미전망대', '14:10', 40, 0, '바람이 세면 오래 있지 않아요.'),
('incheon_wolmi', 4, 2, '월미문화의거리 & 달빛음악분수', '16:00', 55, 0, '분수 시간과 관계없이 바닷길만 걸어도 충분해요.'),
-- daejeon_art
('daejeon_art', 1, 3, '한밭수목원', '09:40', 75, 0, '산책로를 보고 한 구역만 골라 걷기.'),
('daejeon_art', 2, 3, '이응노 미술관', '11:30', 65, 8000, '작품 설명도 천천히 읽을 수 있게 넉넉히 잡았어요.'),
('daejeon_art', 3, 3, '대전예술의전당', '14:00', 35, 0, '공연 예매 없이 바깥 광장 쪽만 봐도 돼요.'),
-- daejeon_science
('daejeon_science', 1, 3, '지질박물관', '10:00', 65, 0, '돌과 화석 코너를 먼저 볼래요.'),
('daejeon_science', 2, 3, '화폐박물관', '11:40', 50, 0, '동전 도안을 비교해 보기.'),
('daejeon_science', 3, 3, '국립중앙과학관', '14:10', 105, 10000, '전부 보려 하지 말고 관심 있는 전시관 위주로.'),
-- daejeon_yuseong
('daejeon_yuseong', 1, 3, '충남대학교박물관', '10:00', 60, 0, '관람 가능 여부를 확인하고 대학 산책 시간 확보.'),
('daejeon_yuseong', 2, 3, '유성온천공원', '12:10', 40, 0, '걷다가 따뜻한 음료 챙기기.'),
('daejeon_yuseong', 3, 3, '유성 족욕체험장', '14:00', 35, 0, '이용할 수 있으면 발 닦을 수건을 꺼내요.'),
('daejeon_yuseong', 4, 3, '유림공원', '15:45', 45, 0, '귀갓길에 하천 옆으로 한 바퀴.'),
-- daegu_old
('daegu_old', 1, 4, '동산청라언덕', '09:50', 40, 0, '언덕길 시작 전에 물 한 모금.'),
('daegu_old', 2, 4, '근대문화체험관 계산예가', '11:10', 55, 0, '옛집의 구조를 눈여겨봐요.'),
('daegu_old', 3, 4, '대구약령시 한방의료체험타운', '13:20', 60, 15000, '체험은 당일 가능한 게 있을 때만.'),
('daegu_old', 4, 4, '경상감영공원', '15:10', 40, 0, '북적이는 길에서 벗어나 잠깐 쉬어요.'),
-- daegu_lake
('daegu_lake', 1, 4, '국립대구박물관', '10:00', 95, 0, '전시 제목을 보고 관심 있는 쪽부터.'),
('daegu_lake', 2, 4, '들안길먹거리타운', '12:30', 70, 20000, '각자 점심 몫으로 잡아 둔 금액이에요.'),
('daegu_lake', 3, 4, '수성못상화동산', '14:40', 40, 0, '못에 도착하면 반 바퀴만 걸어도 괜찮아요.'),
('daegu_lake', 4, 4, '수성못 유원지', '16:00', 50, 0, '해가 기울 때 호수 쪽에 잠시 머물기.'),
-- gwangju_yangnim
('gwangju_yangnim', 1, 5, '양림미술관', '10:40', 50, 0, '문이 닫혀 있으면 골목 걷는 시간을 늘려요.'),
('gwangju_yangnim', 2, 5, '오방 최흥종 기념관', '11:50', 45, 0, '기념관에서 본 이야기를 서로 하나씩 얘기해요.'),
('gwangju_yangnim', 3, 5, '이장우가옥', '13:30', 45, 0, '가옥 주변에서는 목소리를 낮춰 걷기.'),
('gwangju_yangnim', 4, 5, '양림동 선교사 묘지', '15:30', 40, 0, '언덕을 올라가는 길에서 잠깐 쉬었다 가요.'),
-- gwangju_center
('gwangju_center', 1, 5, '국립아시아문화전당', '10:00', 105, 15000, '전시를 하나 골라 넉넉히 보기.'),
('gwangju_center', 2, 5, '금남로공원 금남나비정원', '12:30', 35, 0, '날이 따뜻하면 여기서 잠깐 쉬었다 가요.'),
('gwangju_center', 3, 5, '충장로', '14:00', 55, 0, '골목으로 한 번만 새고 다음 장소로.'),
('gwangju_center', 4, 5, '광주 대인시장 (대인예술시장)', '15:50', 55, 15000, '시장 간식 몫만 예산에 적어 뒀어요.'),
-- busan_dongbaek
('busan_dongbaek', 1, 6, '누리마루 APEC하우스', '09:40', 45, 0, '바다 쪽 창이 있는 방향부터 둘러보기.'),
('busan_dongbaek', 2, 6, '해운대 동백섬', '11:00', 55, 0, '계단이 젖었으면 평탄한 길을 택해요.'),
('busan_dongbaek', 3, 6, '해운대해수욕장', '13:40', 60, 0, '점심 뒤 백사장으로 나가 바람 쐬기.'),
-- busan_mipo
('busan_mipo', 1, 6, '미포항', '10:20', 40, 0, '방파제 끝까지 갈지는 바람 보고 결정.'),
('busan_mipo', 2, 6, '해운대 그린레일웨이 (미포~송정 구간)', '11:50', 60, 0, '전 구간 대신 미포 근처만 산책.'),
('busan_mipo', 3, 6, '해운대 달맞이길', '14:10', 55, 0, '오르막에선 쉬엄쉬엄. 전망 보이는 곳에서 멈춰요.'),
('busan_mipo', 4, 6, '해운대 블루라인파크', '16:10', 50, 20000, '탑승하고 싶을 때 쓰는 여유 예산만 넣어요.'),
-- busan_gwangan
('busan_gwangan', 1, 6, '삼익비치수변공원', '10:30', 35, 0, '해변의 남쪽부터 시작해요.'),
('busan_gwangan', 2, 6, '광안리해수욕장', '11:40', 60, 0, '일행이 모일 위치를 먼저 정해 둬요.'),
('busan_gwangan', 3, 6, '광안리해변 테마거리', '14:10', 45, 0, '해변 뒤쪽 골목으로 잠깐 돌아보기.'),
('busan_gwangan', 4, 6, '민락해변공원', '16:00', 50, 0, '다리 쪽을 바라보며 쉬고 돌아가요.'),
-- ulsan_garden
('ulsan_garden', 1, 7, '태화강 전망대', '09:50', 45, 0, '강 건너 걸을 방향을 먼저 살펴봐요.'),
('ulsan_garden', 2, 7, '태화강 국가정원 십리대숲 (은하수길)', '11:20', 60, 0, '숲길 바닥이 미끄러우면 우회해요.'),
('ulsan_garden', 3, 7, '태화강 국가정원', '13:30', 80, 0, '오후엔 각자 마음에 드는 정원을 골라 걷기.'),
('ulsan_garden', 4, 7, '태화강 은하수 다리', '16:00', 25, 0, '다리 위에서 강을 한 번 더 보고 돌아가요.'),
-- ulsan_whale
('ulsan_whale', 1, 7, '장생포 문화창고', '10:00', 60, 5000, '층마다 다 보기보다 관심 있는 곳 위주로.'),
('ulsan_whale', 2, 7, '장생옛길& 장생포 둘레길', '11:45', 55, 0, '갈림길에서 해안 쪽으로 내려가요.'),
('ulsan_whale', 3, 7, '장생포고래박물관', '14:00', 75, 8000, '큰 전시물 보고 이야기 나눌 시간 남기기.'),
('ulsan_whale', 4, 7, '장생포 모노레일', '16:00', 40, 15000, '탑승은 당일 대기 시간을 보고 정해요.'),
-- suwon_palace
('suwon_palace', 1, 31, '팔달문시장', '10:00', 55, 15000, '간식은 일행끼리 나눠 먹으려고요.'),
('suwon_palace', 2, 31, '수원 공방거리', '11:25', 50, 0, '관심 가는 공방만 들러 다음 일정은 느슨하게.'),
('suwon_palace', 3, 31, '화성행궁', '13:40', 80, 7000, '행궁 마당을 중심으로 둘러봐요.'),
('suwon_palace', 4, 31, '수원 화령전', '15:40', 40, 0, '행궁 뒤 조용한 길까지 이어 걸어요.'),
-- suwon_wall
('suwon_wall', 1, 31, '수원 화성 [유네스코 세계유산]', '09:40', 65, 0, '성벽은 전 구간 대신 북쪽 일부만.'),
('suwon_wall', 2, 31, '화홍문(華虹門)', '11:20', 35, 0, '물길이 지나는 아치 아래로 시선을 내려 보세요.'),
('suwon_wall', 3, 31, '방화수류정(동북각루)', '13:30', 50, 0, '점심 먹고 용연을 바라보며 앉아 있어요.'),
('suwon_wall', 4, 31, '행궁동 벽화마을', '15:15', 50, 0, '주거 골목이라 집 앞에서는 오래 서 있지 않아요.'),
('suwon_wall', 5, 31, '수원시립미술관', '16:50', 55, 12000, '입장 가능 시각을 확인하고 가요.'),
-- gangneung_old
('gangneung_old', 1, 32, '강릉 대도호부 관아', '10:00', 65, 0, '관아 마당의 동선을 지도에 체크해 두기.'),
('gangneung_old', 2, 32, '강릉 임영관 삼문', '11:30', 30, 0, '지붕보다 기둥에 먼저 눈이 가는지 볼래요.'),
('gangneung_old', 3, 32, '강릉 남산공원', '13:40', 45, 0, '가벼운 오르막이라 점심 뒤에 배치했어요.'),
('gangneung_old', 4, 32, '강릉단오제전수교육관', '15:15', 55, 0, '단오에 관한 설명을 읽고 내려와요.'),
-- gangneung_lake
('gangneung_lake', 1, 32, '참소리축음기·에디슨과학박물관', '10:00', 75, 20000, '소리 나는 전시를 중심으로 구경하기.'),
('gangneung_lake', 2, 32, '경포호수광장', '12:05', 55, 0, '호수를 다 돌기보다 물가 쪽만 걸어요.'),
('gangneung_lake', 3, 32, '강릉 경포해수욕장', '14:10', 55, 0, '파도가 높으면 백사장 뒤편으로 다녀요.'),
('gangneung_lake', 4, 32, '강문해변', '16:00', 50, 0, '사진 한 장만 찍고 바다 보며 쉬기.'),
-- gangneung_coast
('gangneung_coast', 1, 32, '송정해변(송정해수욕장)', '10:30', 60, 0, '그늘 쪽 산책길로 시작해요.'),
('gangneung_coast', 2, 32, '안목해변', '13:20', 65, 10000, '따뜻한 음료는 각자 마실 만큼만.'),
('gangneung_coast', 3, 32, '강릉 안목해맞이공원', '15:10', 40, 0, '해안 쪽 전망을 끝으로 돌아와요.'),
-- cheongju_art
('cheongju_art', 1, 33, '국립현대미술관 청주', '10:15', 90, 0, '보고 싶은 층부터 정하고 들어가요.'),
('cheongju_art', 2, 33, '수암골 벽화마을', '13:20', 55, 0, '언덕길은 두세 골목만 골라 걸어요.'),
('cheongju_art', 3, 33, '청주향교', '15:00', 40, 0, '안쪽에 못 들어가면 바깥길만 돌아요.'),
('cheongju_art', 4, 33, '청주 용두사지 철당간', '16:10', 35, 0, '광장에 서서 기둥 위까지 천천히 올려다보기.'),
-- cheongju_history
('cheongju_history', 1, 33, '청주백제유물전시관', '10:10', 65, 0, '어제와 다른 시대의 물건을 보고 싶었어요.'),
('cheongju_history', 2, 33, '청주 흥덕사지', '11:50', 45, 0, '절터를 걸으며 자료에서 본 위치 찾기.'),
('cheongju_history', 3, 33, '청주시립미술관', '14:30', 70, 10000, '오후는 실내에 앉아 쉬는 시간까지 넣어요.'),
-- cheongju_fort
('cheongju_fort', 1, 33, '국립청주박물관', '10:00', 85, 0, '초행이라 전시실 안내도부터 보기.'),
('cheongju_fort', 2, 33, '청주 상당산성', '13:30', 75, 0, '성벽 일부만 돌고 내려와요.'),
('cheongju_fort', 3, 33, '상당산성자연휴양림', '15:40', 50, 5000, '길이 얼면 무리하지 말고 입구에서 돌아오기.'),
-- gyeongju_center
('gyeongju_center', 1, 35, '경주 대릉원 일원', '09:30', 65, 5000, '돌담을 따라 먼저 걷고 안으로 들어가요.'),
('gyeongju_center', 2, 35, '경주 황리단길', '11:30', 75, 18000, '점심에 쓸 돈만 따로 잡아 둬요.'),
('gyeongju_center', 3, 35, '경주 첨성대', '14:00', 50, 0, '멀리서 전체 풍경을 보고 가까이 가기.'),
('gyeongju_center', 4, 35, '월정교', '16:10', 55, 0, '다리 건너 물가에서 쉬어 가요.'),
-- gyeongju_museum
('gyeongju_museum', 1, 35, '국립경주박물관 신라천년서고', '10:20', 60, 0, '전날 본 유적 자료를 찾아봐요.'),
('gyeongju_museum', 2, 35, '경주 동궁과 월지', '13:10', 65, 5000, '연못을 따라 걷되 사람 많으면 사진은 한두 장만.'),
('gyeongju_museum', 3, 35, '경주 진평왕릉', '15:30', 50, 0, '그늘이 적으니 물을 미리 챙겨요.'),
-- gyeongju_bomun
('gyeongju_bomun', 1, 35, '명활산성', '09:50', 55, 0, '숲길 사정에 따라 입구 근처까지만.'),
('gyeongju_bomun', 2, 35, '보문호', '11:20', 60, 0, '물가 길은 절반도 안 돌아도 좋아요.'),
('gyeongju_bomun', 3, 35, '경주 보문관광단지', '13:45', 45, 0, '점심 뒤 넓은 길을 따라 걷기.'),
('gyeongju_bomun', 4, 35, '보문정 (경주)', '15:40', 45, 0, '연못 옆에서 오늘 코스를 마쳐요.'),
-- gyeongju_bulguk
('gyeongju_bulguk', 1, 35, '경주 불국사 [유네스코 세계유산]', '09:50', 90, 10000, '전각 사이 계단은 천천히 올라요.'),
('gyeongju_bulguk', 2, 35, '동리목월문학관', '12:50', 60, 5000, '짧은 시 한 편씩 골라서 읽어 보기.'),
('gyeongju_bulguk', 3, 35, '불리단길', '15:00', 55, 15000, '늦은 간식 예산을 이쪽에 남겨요.'),
-- jeonju_gate
('jeonju_gate', 1, 37, '경기전', '09:50', 75, 7000, '숲길에 잠깐 들렀다가 마당으로 돌아와요.'),
('jeonju_gate', 2, 37, '전주전동성당', '11:35', 35, 0, '예배 중이면 바깥에서만 조용히 보기.'),
('jeonju_gate', 3, 37, '전주 풍남문', '13:15', 35, 0, '길 건널 때 서두르지 말고 건너편에서 전체 보기.'),
('jeonju_gate', 4, 37, '전주 남부시장', '14:45', 65, 20000, '간식은 각자 하나씩 골라 나눠 먹기.'),
-- jeonju_river
('jeonju_river', 1, 37, '전주공예품전시관', '10:00', 55, 0, '집에서는 잘 안 쓰는 색과 재료부터 눈에 들어와요.'),
('jeonju_river', 2, 37, '자만마을 벽화갤러리', '11:35', 50, 0, '오르막에서 쉬어 갈 자리 먼저 보기.'),
('jeonju_river', 3, 37, '전주한벽문화관', '13:55', 55, 0, '마당을 지나 천변 쪽으로 내려가요.'),
('jeonju_river', 4, 37, '한벽당', '15:30', 40, 0, '물 흐르는 소리 듣다가 다리 쪽으로 돌아가기.'),
-- jeonju_books
('jeonju_books', 1, 37, '전주 풍패지관 (전주객사)', '10:00', 45, 0, '대로 안쪽에서 대문 방향을 살펴보기.'),
('jeonju_books', 2, 37, '전주 동문예술거리', '11:30', 50, 0, '책방 창문에 붙은 안내부터 읽어 봐요.'),
('jeonju_books', 3, 37, '동문헌책도서관', '13:30', 60, 0, '여행에 들고 갈 책 한 권을 상상하며 구경.'),
('jeonju_books', 4, 37, '최명희문학관', '15:20', 60, 0, '천천히 읽은 문장 하나만 기억해 가요.');

INSERT INTO tmp_u3_stops (route_key, seq, area_code, title, visit_time, stay_minutes, cost, memo) VALUES
-- jeju_seongsan
('jeju_seongsan', 1, 39, '성산일출봉 [유네스코 세계자연유산]', '09:30', 90, 5000, '바람이 세면 아래쪽 산책로만 걸어요.'),
('jeju_seongsan', 2, 39, '성산 해촌', '11:40', 65, 20000, '점심 먹고 해변으로 가기 전에 물을 챙겨요.'),
('jeju_seongsan', 3, 39, '광치기해변', '13:20', 50, 0, '모래사장에서 일출봉 쪽을 바라봐요.'),
('jeju_seongsan', 4, 39, '신양 섭지해수욕장', '15:10', 55, 0, '숙소로 돌아가기 전에 물가에서 쉬어요.'),
-- jeju_gujwa_east
('jeju_gujwa_east', 1, 39, '종달리해변', '10:10', 50, 0, '파도가 닿는 쪽보다 해안길을 따라 걸어요.'),
('jeju_gujwa_east', 2, 39, '종달해녀의집', '11:40', 70, 20000, '일행 점심 약속은 여기서 잡아요.'),
('jeju_gujwa_east', 3, 39, '하도해변', '13:30', 55, 0, '물빛이 달라지는 쪽을 보면서 쉬어 가요.'),
('jeju_gujwa_east', 4, 39, '세화해변', '15:20', 60, 0, '해변 근처에서 오늘 찍은 사진을 함께 골라요.'),
-- jeju_gujwa_west
('jeju_gujwa_west', 1, 39, '비자림', '09:40', 80, 3000, '숲 초입에서 안내도를 보고 걸을 구간을 고르기.'),
('jeju_gujwa_west', 2, 39, '월정리해변(월정리해수욕장)', '12:30', 60, 0, '점심 뒤 백사장에서 잠깐 바람 쐬기.'),
('jeju_gujwa_west', 3, 39, '김녕성세기해변 (김녕해수욕장)', '14:10', 50, 0, '월정리와 바닷빛이 어떻게 다른지 봐요.'),
('jeju_gujwa_west', 4, 39, '김녕항 / 김녕포구', '15:40', 45, 0, '배가 드나드는 길을 피해 항구 안쪽을 걸어요.'),
-- jeju_hallim
('jeju_hallim', 1, 39, '협재포구', '10:10', 40, 0, '포구에서 비양도 방향을 바라보고 출발해요.'),
('jeju_hallim', 2, 39, '협재해수욕장', '11:20', 55, 0, '맑으면 모래 위에 앉아 한동안 바다를 봐요.'),
('jeju_hallim', 3, 39, '쌍용굴(한림공원)', '13:40', 70, 15000, '동굴과 공원 산책 시간을 함께 잡았어요.'),
('jeju_hallim', 4, 39, '금능포구', '15:50', 45, 0, '돌담 쪽을 따라 걷고 숙소로 돌아가요.'),
-- jeju_gotjawal
('jeju_gotjawal', 1, 39, '환상숲곶자왈공원', '10:00', 75, 10000, '흙길과 돌길이 이어져 걸음은 여유 있게.'),
('jeju_gotjawal', 2, 39, '오설록 티뮤지엄', '12:00', 70, 12000, '찻잎을 구경하고 마실 것 하나 고르기.'),
('jeju_gotjawal', 3, 39, '제주곶자왈도립공원', '14:30', 75, 5000, '발밑이 편한 구간을 골라 짧게 돌아요.'),
-- jeju_sanbang
('jeju_sanbang', 1, 39, '산방산(제주)', '09:50', 55, 0, '산 전체가 보이는 곳에서 잠깐 멈춰요.'),
('jeju_sanbang', 2, 39, '용머리해안', '11:20', 60, 5000, '파도나 물때로 출입이 제한되면 사계에서 더 쉬어요.'),
('jeju_sanbang', 3, 39, '사계해변', '13:40', 50, 0, '점심 뒤에 모래밭과 산이 겹쳐 보이는 자리를 찾아요.'),
('jeju_sanbang', 4, 39, '송악산', '15:20', 70, 0, '바람이 약하면 둘레길 일부를 걸어요.'),
-- jeju_seogwipo
('jeju_seogwipo', 1, 39, '천지연폭포 (제주도 국가지질공원)', '09:40', 65, 5000, '폭포까지 이어지는 물가 길을 먼저 걸어요.'),
('jeju_seogwipo', 2, 39, '새섬 새연교', '11:20', 50, 0, '다리 가운데에서 항구 쪽을 한 번 돌아보기.'),
('jeju_seogwipo', 3, 39, '이중섭거리', '13:30', 55, 0, '점심을 먹고 가게와 담장 사이 골목을 둘러봐요.'),
('jeju_seogwipo', 4, 39, '정방폭포', '15:10', 55, 5000, '계단은 천천히 내려가고 젖은 바위는 피해요.'),
-- yeosu_old_port
('yeosu_old_port', 1, 38, '이순신광장', '11:00', 45, 0, '광장에서 만나 항구로 걸을 방향을 정해요.'),
('yeosu_old_port', 2, 38, '고소동 천사벽화마을', '13:15', 60, 0, '점심 뒤 골목을 걷다가 바다가 보이면 잠깐 서요.'),
('yeosu_old_port', 3, 38, '여수해양공원', '15:20', 55, 0, '물가 벤치에서 다리 쪽을 바라보며 쉬어요.'),
('yeosu_old_port', 4, 38, '하멜등대', '17:00', 45, 0, '등대 옆에서 해 질 무렵 항구를 바라봐요.'),
-- yeosu_odongdo
('yeosu_odongdo', 1, 38, '여수세계박람회 스카이타워', '09:40', 50, 5000, '전망대에서 오늘 걸을 항구 쪽을 찾아요.'),
('yeosu_odongdo', 2, 38, '아쿠아플라넷 여수', '11:00', 85, 35000, '보고 싶은 수조를 두세 곳 골라 넉넉하게 봐요.'),
('yeosu_odongdo', 3, 38, '여수신항(여수엑스포항)', '13:40', 40, 0, '점심 뒤 부두 쪽으로 바람 쐬러 가요.'),
('yeosu_odongdo', 4, 38, '오동도 등대', '15:15', 75, 0, '방파제를 건너 섬길로 올라가고 돌아올 시간도 남겨요.');

UPDATE tmp_u3_stops s
SET s.attraction_no = (
    SELECT a.no FROM attractions a
    WHERE a.area_code = s.area_code AND CAST(a.title AS BINARY) = CAST(s.title AS BINARY)
      AND a.first_image1 IS NOT NULL AND a.first_image1 <> ''
      AND a.latitude IS NOT NULL AND a.longitude IS NOT NULL
    ORDER BY a.no LIMIT 1
);

-- 여행방 원본은 고정 ID로 찾고 초대 토큰은 삽입할 때 만든다.
CREATE TEMPORARY TABLE tmp_u3_rooms (
    room_no INT PRIMARY KEY,
    room_id CHAR(36) NOT NULL UNIQUE,
    owner_no INT NOT NULL,
    title VARCHAR(40) NOT NULL,
    window_from INT NOT NULL,
    window_to INT NOT NULL,
    trip_from INT NULL,
    budget INT NULL,
    days_ago INT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO tmp_u3_rooms VALUES
(1, 'a018d97e-96ab-4c59-92f2-aa93146fc751', 1, '월미도 날짜 맞추는 중',  15,  23, NULL,   NULL,  3),
(2, 'bae1b6a5-4874-474a-a332-bbfc68220a1d', 3, '강릉 바다팀 코스 투표',  20,  27,   22, 170000,  9),
(3, 'c9284209-dd37-4d04-b0f4-d7ba0cd7c220', 5, '경주 골목 여행 완료',   -10,  -4,   -8, 160000, 24);

DELETE r FROM tmp_u3_rooms r
LEFT JOIN tmp_u3_people owner_seed ON owner_seed.person_no = r.owner_no
WHERE owner_seed.person_no IS NULL
   OR NOT EXISTS (SELECT 1 FROM members m WHERE m.user_id = 'ssafy' AND m.role = 'USER')
   OR EXISTS (SELECT 1 FROM trip_rooms x WHERE x.room_id = r.room_id);

-- 공개 계획 24개와 여행방 계획안 4개. 날짜별 동선은 배열 순서대로 읽는다.
CREATE TEMPORARY TABLE tmp_u3_plans (
    seed_no INT PRIMARY KEY,
    person_no INT NOT NULL,
    room_no INT NULL,
    title VARCHAR(100) NOT NULL,
    start_in INT NOT NULL,
    budget INT NOT NULL,
    memo VARCHAR(1000) NOT NULL,
    default_mode VARCHAR(10) NOT NULL,
    featured_note VARCHAR(100) NULL,
    routes JSON NOT NULL,
    like_limit INT NOT NULL DEFAULT 0,
    like_count INT NOT NULL DEFAULT 0,
    plan_id INT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO tmp_u3_plans (seed_no, person_no, room_no, title, start_in, budget, memo, default_mode, featured_note, routes, like_limit) VALUES
( 1, 2, NULL, '서울 지붕선과 남산 숲길 1박', 14, 155000, '궁 지붕선을 올려다보는 날과 남산 숲길 걷는 날을 나눴어요.', 'WALK',
 '궁과 숲을 하루씩 걸어 보는 서울 입문 코스', JSON_ARRAY('seoul_palace', 'seoul_namsan'), 7),
( 2, 0, NULL, '궁 담장 따라 서울에서 사흘', 27, 240000, '첫날은 궁 동쪽, 다음날은 북촌. 마지막에는 남산으로 넘어가요.', 'WALK',
 NULL, JSON_ARRAY('seoul_east', 'seoul_palace', 'seoul_namsan'), 8),
( 3, 1, NULL, '항구에서 송도까지 인천 1박', 12, 150000, '개항장 골목과 송도 물길을 하루씩 비교해 보고 싶어요.', 'WALK',
 '오래된 항구와 새 도시를 한 번에', JSON_ARRAY('incheon_port', 'incheon_songdo'), 6),
( 4, 8, NULL, '월미 바람 속 인천 2박', 23, 220000, '월미도에서는 해가 떨어지기 전에 바닷가를 걸으려고요.', 'WALK',
 NULL, JSON_ARRAY('incheon_wolmi', 'incheon_port', 'incheon_songdo'), 5),
( 5, 7, NULL, '대전에서 미술 보고 수목원 1박', 15, 145000, '빨리 돌아보기 아까운 곳이 많아서 전시는 하루 한두 곳만.', 'WALK',
 '수목원과 과학관에서 실내외를 고루 즐겨요', JSON_ARRAY('daejeon_art', 'daejeon_science'), 5),
( 6, 4, NULL, '대전 박물관 노트 들고 2박', 30, 230000, '과학관에서 시작해 미술관을 보고 유성에서 발 쉬는 순서예요.', 'TRANSIT',
 NULL, JSON_ARRAY('daejeon_science', 'daejeon_art', 'daejeon_yuseong'), 6),
( 7, 5, NULL, '대구 오래된 골목과 수성못 1박', 17, 155000, '언덕에서 바라본 도시와 호숫가 모습을 둘 다 사진에 담아 봐요.', 'TRANSIT',
 '골목길과 호수 산책을 나눠 고른 대구 코스', JSON_ARRAY('daegu_old', 'daegu_lake'), 5),
( 8, 3, NULL, '대구 1박, 수성못에서 시작', 35, 160000, '먼저 호수에서 바람 쐬고, 다음 날은 골목마다 잠깐씩 멈춰요.', 'TRANSIT',
 NULL, JSON_ARRAY('daegu_lake', 'daegu_old'), 6),
( 9, 7, NULL, '양림과 금남로 사이 광주 1박', 20, 155000, '양림동에서 골목 산책을 하고 다음 날 전시를 길게 잡았어요.', 'WALK',
 '광주의 골목과 전시를 천천히 보는 주말', JSON_ARRAY('gwangju_yangnim', 'gwangju_center'), 6),
(10, 2, NULL, '광주 전시 한 편과 양림 언덕 1박', 39, 150000, '금남로에서 먼저 만나고 숙소에 짐을 푼 뒤 이튿날 언덕으로 가요.', 'WALK',
 NULL, JSON_ARRAY('gwangju_center', 'gwangju_yangnim'), 5),
(11, 6, NULL, '해운대에서 광안리까지 부산 2박', 19, 255000, '동백섬, 미포, 광안리 순으로 날마다 바다를 한 곳씩 골라요.', 'WALK',
 '부산 바다를 세 동네에서 바라보는 2박 코스', JSON_ARRAY('busan_dongbaek', 'busan_mipo', 'busan_gwangan'), 8),
(12, 1, NULL, '부산 파도 소리만 챙기는 1박', 33, 165000, '광안리에서 오래 쉬고 다음 날은 동백섬의 숲길만 욕심내요.', 'WALK',
 NULL, JSON_ARRAY('busan_gwangan', 'busan_dongbaek'), 8),
(13, 4, NULL, '울산 대숲과 고래 마을 1박', 22, 165000, '첫날은 강, 둘째 날은 항구. 둘 다 풍경을 오래 보는 일정이에요.', 'WALK',
 '태화강과 장생포를 하루씩 나눠 가볍게', JSON_ARRAY('ulsan_garden', 'ulsan_whale'), 5),
(14, 8, NULL, '장생포 먼저, 울산 강바람 1박', 34, 175000, '고래 이야기부터 듣고 다음 날 대숲에서 속도를 늦춰요.', 'WALK',
 NULL, JSON_ARRAY('ulsan_whale', 'ulsan_garden'), 6),
(15, 0, NULL, '수원 시장에서 성곽까지 1박', 16, 135000, '간식은 시장에서 하나씩. 이튿날 성벽 쪽은 편한 신발로 걸어요.', 'WALK',
 '성곽 안팎을 걷기 좋은 수원 주말 일정', JSON_ARRAY('suwon_palace', 'suwon_wall'), 7),
(16, 5, NULL, '수원 화홍문부터 걷는 1박', 40, 130000, '북쪽 성벽을 먼저 보고, 다음 날은 공방거리에서 각자 시간을 보내요.', 'WALK',
 NULL, JSON_ARRAY('suwon_wall', 'suwon_palace'), 5),
(17, 3, NULL, '강릉 골목과 경포에 나눠 쓰는 2박', 18, 240000, '관아, 경포호, 안목 순서로. 사진 말고 소리도 기억하고 싶어요.', 'WALK',
 '관아 골목과 두 갈래 해안 산책을 묶었어요', JSON_ARRAY('gangneung_old', 'gangneung_lake', 'gangneung_coast'), 8),
(18, 2, NULL, '강릉 바다부터 천천히 1박', 31, 170000, '바다 쪽 먼저 보고 이튿날 기차 타기 전에 시내 옛길을 밟아요.', 'WALK',
 NULL, JSON_ARRAY('gangneung_coast', 'gangneung_old'), 7),
(19, 8, NULL, '청주 오래된 물건과 성벽 2박', 21, 230000, '미술관, 유적, 산성에 하루씩. 비가 오면 노천 산책을 줄여요.', 'TRANSIT',
 NULL, JSON_ARRAY('cheongju_art', 'cheongju_history', 'cheongju_fort'), 6),
(20, 1, NULL, '청주 산성 바깥까지 1박', 37, 165000, '산성은 체력 남는 첫날에, 다음 날은 평지와 실내 위주예요.', 'CAR',
 NULL, JSON_ARRAY('cheongju_fort', 'cheongju_history'), 5),
(21, 5, NULL, '경주 담장부터 보문호까지 3박', 24, 310000, '도심에서 시작해 왕릉, 호수, 불국사 쪽으로 날마다 동네를 바꿔요.', 'TRANSIT',
 '유적과 호수에 하루씩 고르게 시간을 쓴 경주 코스', JSON_ARRAY('gyeongju_center', 'gyeongju_museum', 'gyeongju_bomun', 'gyeongju_bulguk'), 8),
(22, 6, NULL, '신라 유적과 전주 한옥 4박', 43, 430000, '경주에 이틀 있다가 이동일을 겸해 전주로 넘어가요. 날마다 걸을 곳은 한 동네만.', 'TRANSIT',
 NULL, JSON_ARRAY('gyeongju_center', 'gyeongju_bulguk', 'jeonju_books', 'jeonju_gate', 'jeonju_river'), 8),
(23, 7, NULL, '전주 마당과 천변 2박', 26, 225000, '첫날에 경기전을 보고, 둘째 날은 천변, 마지막 날은 책과 골목에 시간을 써요.', 'WALK',
 NULL, JSON_ARRAY('jeonju_gate', 'jeonju_river', 'jeonju_books'), 7),
(24, 4, NULL, '전주 책 골목과 시장 1박', 32, 145000, '책 구경하다 배고프면 다음 날 시장에서 만나요. 귀갓길은 너무 늦추지 않으려고요.', 'WALK',
 NULL, JSON_ARRAY('jeonju_books', 'jeonju_gate'), 6),
(25, 3, 2, '강릉 A안 · 경포와 안목', 22, 170000, '바다와 호수에 하루씩 써요.', 'WALK',
 NULL, JSON_ARRAY('gangneung_lake', 'gangneung_coast'), 0),
(26, 0, 2, '강릉 B안 · 관아와 경포', 22, 170000, '도착한 날 시내에 모이고 다음 날 경포에 가요.', 'WALK',
 NULL, JSON_ARRAY('gangneung_old', 'gangneung_lake'), 0),
(27, 5, 3, '경주 A안 · 돌담길과 박물관', -8, 160000, '도심 유적 다음 날은 박물관과 진평왕릉을 가요.', 'TRANSIT',
 NULL, JSON_ARRAY('gyeongju_center', 'gyeongju_museum'), 0),
(28, 6, 3, '경주 B안 · 돌담길과 호수', -8, 160000, '둘째 날 호숫가에서 오래 쉴 수 있어요.', 'WALK',
 NULL, JSON_ARRAY('gyeongju_center', 'gyeongju_bomun'), 0);

-- 제주와 여수 공개 계획. 방에 연결하지 않아 기존 방의 계획안 검사와 독립적으로 적용된다.
INSERT INTO tmp_u3_plans (seed_no, person_no, room_no, title, start_in, budget, memo, default_mode, featured_note, routes, like_limit) VALUES
(29, 3, NULL, '성산에서 월정리까지 제주 동쪽 2박', 28, 300000, '성산 해변에서 시작해 종달과 세화를 지나 마지막 날은 비자림과 김녕을 돌아요.', 'CAR',
 NULL, JSON_ARRAY('jeju_seongsan', 'jeju_gujwa_east', 'jeju_gujwa_west'), 6),
(30, 6, NULL, '협재에서 서귀포까지 제주 서쪽 3박', 25, 395000, '협재 바다, 곶자왈, 산방산에 하루씩 쓰고 마지막 날은 서귀포 폭포와 항구를 걸어요.', 'CAR',
 '협재 해변과 곶자왈을 거쳐 서귀포 구도심으로 이어지는 코스', JSON_ARRAY('jeju_hallim', 'jeju_gotjawal', 'jeju_sanbang', 'jeju_seogwipo'), 8),
(31, 1, NULL, '여수 골목과 오동도 바닷길 1박', 17, 165000, '첫날은 광장에서 하멜등대까지 걷고, 둘째 날은 엑스포항을 지나 오동도로 가요.', 'WALK',
 '구항의 골목과 오동도의 섬길을 하루씩 걷는 여수 코스', JSON_ARRAY('yeosu_old_port', 'yeosu_odongdo'), 7);

CREATE TEMPORARY TABLE tmp_u3_plan_days (
    seed_no INT NOT NULL,
    day_no INT NOT NULL,
    route_key VARCHAR(24) NOT NULL,
    PRIMARY KEY (seed_no, day_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO tmp_u3_plan_days (seed_no, day_no, route_key)
SELECT p.seed_no, j.day_no, j.route_key
FROM tmp_u3_plans p
JOIN JSON_TABLE(p.routes, '$[*]' COLUMNS (
    day_no FOR ORDINALITY,
    route_key VARCHAR(24) PATH '$' ERROR ON EMPTY ERROR ON ERROR
)) j ON TRUE;

-- 같은 계획을 다시 만들지 않고 관광지가 빠진 일정은 통째로 건너뛴다.
DELETE p FROM tmp_u3_plans p
LEFT JOIN tmp_u3_people u ON u.person_no = p.person_no
WHERE u.person_no IS NULL
   OR EXISTS (SELECT 1 FROM plans x WHERE x.user_id = u.user_id AND x.title = p.title)
   OR EXISTS (
       SELECT 1 FROM tmp_u3_plan_days d
       LEFT JOIN tmp_u3_stops s ON s.route_key = d.route_key
       WHERE d.seed_no = p.seed_no AND s.attraction_no IS NULL
   );

DELETE r FROM tmp_u3_rooms r
WHERE r.room_no IN (2, 3)
  AND (SELECT COUNT(*) FROM tmp_u3_plans p WHERE p.room_no = r.room_no) <> 2;

DELETE p FROM tmp_u3_plans p
LEFT JOIN tmp_u3_rooms r ON r.room_no = p.room_no
WHERE p.room_no IS NOT NULL AND r.room_no IS NULL;

CREATE TEMPORARY TABLE tmp_u3_reactions (
    target_kind VARCHAR(10) NOT NULL,
    seed_no INT NOT NULL,
    user_id VARCHAR(20) NOT NULL,
    PRIMARY KEY (target_kind, seed_no, user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO tmp_u3_reactions (target_kind, seed_no, user_id)
SELECT 'PLAN', p.seed_no, u.user_id
FROM tmp_u3_plans p JOIN tmp_u3_people u
    ON u.person_no <> p.person_no AND MOD(u.person_no + p.seed_no, 9) < p.like_limit
WHERE p.room_no IS NULL;

UPDATE tmp_u3_plans p
JOIN (
    SELECT seed_no, COUNT(*) AS likes FROM tmp_u3_reactions
    WHERE target_kind = 'PLAN' GROUP BY seed_no
) x ON x.seed_no = p.seed_no
SET p.like_count = x.likes;

INSERT INTO plans (user_id, title, start_date, end_date, budget, memo, is_public,
                   default_mode, return_mode, hit, engaged_hit, created_at, like_count, featured, featured_note)
SELECT u.user_id, p.title, @u3_today + INTERVAL p.start_in DAY,
       @u3_today + INTERVAL (p.start_in + JSON_LENGTH(p.routes) - 1) DAY,
       p.budget, p.memo, p.room_no IS NULL, p.default_mode, 'NONE',
       IF(p.room_no IS NULL, 14 + MOD(p.seed_no * 23, 125), 0),
       IF(p.room_no IS NULL, 6 + MOD(p.seed_no * 23, 125) DIV 2, 0),
       IF(r.room_no IS NULL, @u3_now - INTERVAL GREATEST(29 - p.seed_no, 0) DAY,
          @u3_now - INTERVAL (r.days_ago - 2) DAY),
       p.like_count, p.featured_note IS NOT NULL, p.featured_note
FROM tmp_u3_plans p
JOIN tmp_u3_people u ON u.person_no = p.person_no
LEFT JOIN tmp_u3_rooms r ON r.room_no = p.room_no
ORDER BY p.seed_no;

UPDATE tmp_u3_plans p
JOIN tmp_u3_people u ON u.person_no = p.person_no
JOIN plans x ON x.user_id = u.user_id AND x.title = p.title
SET p.plan_id = x.plan_id;

INSERT INTO plan_regions (uid, plan_id, day_no, seq, sido_code, gugun_code)
SELECT UUID(), p.plan_id, d.day_no, 1, MIN(a.area_code),
       IF(MIN(a.si_gun_gu_code) = MAX(a.si_gun_gu_code), MIN(a.si_gun_gu_code), NULL)
FROM tmp_u3_plans p
JOIN tmp_u3_plan_days d ON d.seed_no = p.seed_no
JOIN tmp_u3_stops s ON s.route_key = d.route_key
JOIN attractions a ON a.no = s.attraction_no
GROUP BY p.plan_id, d.day_no;

INSERT INTO plan_items (uid, plan_id, region_id, day_no, seq, attraction_no, visit_time, stay_minutes, cost, memo)
SELECT UUID(), p.plan_id, r.region_id, d.day_no, s.seq, s.attraction_no,
       s.visit_time, s.stay_minutes, s.cost, s.memo
FROM tmp_u3_plans p
JOIN tmp_u3_plan_days d ON d.seed_no = p.seed_no
JOIN tmp_u3_stops s ON s.route_key = d.route_key
JOIN plan_regions r ON r.plan_id = p.plan_id AND r.day_no = d.day_no AND r.seq = 1
ORDER BY p.seed_no, d.day_no, s.seq;

INSERT INTO plan_likes (plan_id, user_id, created_at)
SELECT p.plan_id, x.user_id, @u3_now - INTERVAL MOD(p.seed_no, 4) DAY
FROM tmp_u3_reactions x
JOIN tmp_u3_plans p ON p.seed_no = x.seed_no
WHERE x.target_kind = 'PLAN';

INSERT INTO plan_checklists (plan_id, title, category, checked, seq, created_at)
SELECT p.plan_id, c.title, c.category, c.checked, c.seq, @u3_now - INTERVAL 2 DAY
FROM tmp_u3_plans p
JOIN (
    SELECT 2 AS seed_no, 1 AS seq, '충전기와 보조배터리 챙기기' AS title, '소지품' AS category, 1 AS checked
    UNION ALL SELECT 2, 2, '후원 관람 예약 확인', '예약', 0
    UNION ALL SELECT 2, 3, '갑자기 비 올 때 갈 전시 저장', '일정', 0
    UNION ALL SELECT 15, 1, '걷기 편한 신발 신기', '소지품', 1
    UNION ALL SELECT 15, 2, '성곽 날씨와 해 지는 시각 찾아보기', '일정', 0
    UNION ALL SELECT 17, 1, '바람 막아 줄 겉옷', '소지품', 1
    UNION ALL SELECT 17, 2, '귀가 열차 시간 메모', '교통', 1
    UNION ALL SELECT 17, 3, '접는 가방 넣기', '소지품', 0
    UNION ALL SELECT 21, 1, '보문호 걷는 구간 정해 두기', '일정', 0
    UNION ALL SELECT 21, 2, '숙소 예약 문자 저장', '예약', 1
) c ON c.seed_no = p.seed_no;

-- 핫플 사진과 위치는 선택한 관광지의 원본 데이터를 사용한다.
CREATE TEMPORARY TABLE tmp_u3_hotplaces (
    seed_no INT PRIMARY KEY,
    person_no INT NOT NULL,
    route_key VARCHAR(24) NOT NULL,
    stop_seq INT NOT NULL,
    title VARCHAR(100) NOT NULL,
    description VARCHAR(2000) NOT NULL,
    like_count INT NOT NULL DEFAULT 0,
    hotplace_id INT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO tmp_u3_hotplaces (seed_no, person_no, route_key, stop_seq, title, description) VALUES
( 1, 2, 'seoul_palace', 3, '북촌에서 지도 접고 쉰 마당',
 '골목에서 잠깐 벗어나 마당을 보고 있었더니 걷던 속도가 내려갔어요.'),
( 2, 2, 'seoul_namsan', 2, '남산 올라가기 전에 들른 작은 공원',
 '바로 오르막으로 가지 않고 벤치에 앉아서 물 한 병 나눠 마셨어요.'),
( 3, 1, 'incheon_port', 3, '항구 가기 전 자유공원 한 바퀴',
 '높은 데서 내려다보니 방금 걸어 온 길이 어느 쪽인지 보이더라고요.'),
( 4, 1, 'incheon_songdo', 1, '송도에서 문자 모양 구경',
 '친구랑 전시 마지막에 서로 마음에 들었던 글자를 그려 보여 줬어요.'),
( 5, 4, 'daejeon_art', 1, '대전 수목원에서 벤치 찾기',
 '한 바퀴 욕심을 내려놓고 나무 사이만 천천히 걸었는데 기분이 좋았어요.'),
( 6, 7, 'daejeon_science', 2, '대전에서 옛 동전 마주친 날',
 '지갑에 있는 동전이랑 전시 속 옛 동전 무늬를 비교하니 재미있었어요.'),
( 7, 5, 'daegu_old', 1, '대구 골목 시작점의 언덕',
 '아직 골목에 들어가기 전인데 언덕부터 사진 찍느라 한참 서 있었어요.'),
( 8, 8, 'daegu_lake', 3, '수성못에서 반 바퀴만',
 '해가 낮아지기 전에 도착해서 못을 조금 걷고 바람만 쐬고 왔어요.'),
( 9, 7, 'gwangju_yangnim', 3, '양림동 담장과 처마 사이',
 '발걸음 소리도 작아지는 골목이었어요. 마당이 보이는 곳에서 잠깐 멈췄어요.'),
(10, 2, 'gwangju_center', 1, '광주 문화전당에서 한 전시만 보기',
 '시간표 비우고 전시 하나 골랐더니 안내 글도 끝까지 읽게 됐어요.'),
(11, 6, 'busan_mipo', 1, '미포항에 먼저 내려서',
 '기차에서 내리자마자 바닷가로 갔더니 햇빛이 물 위에 부서지는 게 먼저 보였어요.'),
(12, 6, 'busan_gwangan', 4, '민락까지 걷고 나서 본 다리',
 '해변에서 바로 돌아가지 않고 조금 더 걸었더니 다리를 보는 방향이 바뀌었어요.'),
(13, 4, 'ulsan_garden', 2, '태화강 대숲에서 발소리 듣기',
 '바쁜 날이라 오래 못 있었는데 대나무 사이로 몇 분 걸은 것만 기억에 남아요.'),
(14, 1, 'ulsan_whale', 1, '항구에 남은 건물 속 구경',
 '창가에서 항구 쪽을 봤다가 다시 안으로 돌아와 전시를 봤어요.'),
(15, 5, 'suwon_wall', 3, '방화수류정 아래 용연 한 컷',
 '담장 쪽으로 걷다가 물에 비친 정자가 보여서 잠깐 멈췄어요.'),
(16, 3, 'gangneung_lake', 2, '경포호 한 바퀴 대신 광장까지',
 '많이 걷지 않기로 하고 호수가 보이는 곳에 앉았는데 그걸로 충분했어요.'),
(17, 8, 'cheongju_art', 1, '청주에서 층마다 분위기가 달랐던 미술관',
 '처음부터 끝까지 보지 않고 눈에 들어오는 작품 앞에서만 시간을 썼어요.'),
(18, 7, 'jeonju_river', 4, '해 기울 무렵 전주 한벽당',
 '천변에서 들리는 소리를 듣고 있는데 일행도 말이 없어져서 한참 같이 앉아 있었어요.');

INSERT INTO tmp_u3_hotplaces (seed_no, person_no, route_key, stop_seq, title, description) VALUES
(19, 6, 'jeju_hallim', 2, '제주 협재에서 비양도 바라보기',
 '포구에서 걸어와 모래밭에 앉았어요. 구름이 지나갈 때마다 비양도 앞 물빛이 달라져 한참 보고 있었어요.'),
(20, 1, 'yeosu_old_port', 4, '여수 하멜등대 옆에서 본 저녁 항구',
 '해양공원에서 물가를 따라 걸으니 빨간 등대가 나왔어요. 돌아갈 때는 다리에 불이 하나씩 들어오더라고요.');

DELETE h FROM tmp_u3_hotplaces h
LEFT JOIN tmp_u3_people u ON u.person_no = h.person_no
LEFT JOIN tmp_u3_stops s ON s.route_key = h.route_key AND s.seq = h.stop_seq
WHERE u.person_no IS NULL OR s.attraction_no IS NULL
   OR EXISTS (SELECT 1 FROM hotplaces x WHERE x.user_id = u.user_id AND x.title = h.title);

INSERT INTO tmp_u3_reactions (target_kind, seed_no, user_id)
SELECT 'HOTPLACE', h.seed_no, u.user_id
FROM tmp_u3_hotplaces h JOIN tmp_u3_people u
    ON u.person_no <> h.person_no AND MOD(u.person_no * 2 + h.seed_no, 9) < 3 + MOD(h.seed_no, 5);

UPDATE tmp_u3_hotplaces h
JOIN (
    SELECT seed_no, COUNT(*) AS likes FROM tmp_u3_reactions
    WHERE target_kind = 'HOTPLACE' GROUP BY seed_no
) x ON x.seed_no = h.seed_no
SET h.like_count = x.likes;

INSERT INTO hotplaces (user_id, title, content_type_id, visit_date, description, image_path,
                       latitude, longitude, address, sido_code, like_count, hit, engaged_hit, created_at)
SELECT u.user_id, h.title, a.content_type_id, @u3_today - INTERVAL (29 - h.seed_no) DAY, h.description,
       (SELECT photo.first_image1 FROM attractions photo WHERE photo.no = s.attraction_no),
       a.latitude, a.longitude, a.addr1, a.area_code, h.like_count,
       11 + h.seed_no * 4, 6 + h.seed_no * 2, @u3_now - INTERVAL (25 - h.seed_no) DAY
FROM tmp_u3_hotplaces h
JOIN tmp_u3_people u ON u.person_no = h.person_no
JOIN tmp_u3_stops s ON s.route_key = h.route_key AND s.seq = h.stop_seq
JOIN attractions a ON a.no = s.attraction_no
JOIN contenttypes t ON t.content_type_id = a.content_type_id
ORDER BY h.seed_no;

UPDATE tmp_u3_hotplaces h
JOIN tmp_u3_people u ON u.person_no = h.person_no
JOIN hotplaces x ON x.user_id = u.user_id AND x.title = h.title
SET h.hotplace_id = x.hotplace_id;

INSERT INTO hotplace_likes (hotplace_id, user_id, created_at)
SELECT h.hotplace_id, x.user_id, @u3_now - INTERVAL MOD(h.seed_no, 4) DAY
FROM tmp_u3_reactions x
JOIN tmp_u3_hotplaces h ON h.seed_no = x.seed_no AND h.hotplace_id IS NOT NULL
WHERE x.target_kind = 'HOTPLACE';

-- 기본 찜은 계정마다 하나만 준비하고 사용자 폴더도 함께 채운다.
INSERT INTO bookmark_folders (user_id, name, is_default, created_at)
SELECT u.user_id, '기본 찜', 1, @u3_now - INTERVAL 4 DAY
FROM tmp_u3_people u
LEFT JOIN bookmark_folders f ON f.user_id = u.user_id AND (f.is_default = 1 OR f.name = '기본 찜')
WHERE u.person_no IN (0, 1, 3, 7) AND f.folder_id IS NULL;

INSERT INTO bookmark_folders (user_id, name, is_default, created_at)
SELECT u.user_id, x.name, 0, @u3_now - INTERVAL 3 DAY
FROM tmp_u3_people u
JOIN (
    SELECT 0 AS person_no, '산책하기 좋은 날' AS name
    UNION ALL SELECT 0, '친구랑 보고 싶은 전시'
    UNION ALL SELECT 1, '물가 한 바퀴'
    UNION ALL SELECT 3, '강릉 또 가면'
    UNION ALL SELECT 7, '책과 골목'
) x ON x.person_no = u.person_no
LEFT JOIN bookmark_folders f ON f.user_id = u.user_id AND f.name = x.name
WHERE f.folder_id IS NULL;

INSERT INTO bookmarks (folder_id, user_id, target_type, attraction_no, memo, created_at)
SELECT f.folder_id, u.user_id, 'ATTRACTION', s.attraction_no, x.memo, @u3_now - INTERVAL 2 DAY
FROM tmp_u3_people u
JOIN (
    SELECT 0 AS person_no, NULL AS folder_name, 'suwon_wall' AS route_key, 3 AS stop_seq, '성벽 돌고 여기서 쉬기' AS memo
    UNION ALL SELECT 0, '산책하기 좋은 날', 'seoul_namsan', 3, '밑창 편한 신발'
    UNION ALL SELECT 0, '산책하기 좋은 날', 'ulsan_garden', 2, '그늘길'
    UNION ALL SELECT 0, '친구랑 보고 싶은 전시', 'incheon_songdo', 1, '글자 좋아하는 친구랑'
    UNION ALL SELECT 0, '친구랑 보고 싶은 전시', 'cheongju_art', 1, '기차 내려서 같이 이동'
    UNION ALL SELECT 1, '물가 한 바퀴', 'incheon_wolmi', 4, '일몰 전에 걷기'
    UNION ALL SELECT 1, '물가 한 바퀴', 'busan_gwangan', 4, '다리 사진'
    UNION ALL SELECT 3, '강릉 또 가면', 'gangneung_coast', 1, '다음엔 오전에'
    UNION ALL SELECT 7, '책과 골목', 'jeonju_books', 3, '책 빌릴 수 있는지 현장에서 확인'
) x ON x.person_no = u.person_no
JOIN bookmark_folders f ON f.user_id = u.user_id
    AND ((x.folder_name IS NULL AND f.is_default = 1) OR f.name = x.folder_name)
JOIN tmp_u3_stops s ON s.route_key = x.route_key AND s.seq = x.stop_seq AND s.attraction_no IS NOT NULL
LEFT JOIN bookmarks b ON b.folder_id = f.folder_id AND b.attraction_no = s.attraction_no
WHERE b.bookmark_id IS NULL;

INSERT INTO bookmarks (folder_id, user_id, target_type, hotplace_id, memo, created_at)
SELECT f.folder_id, u.user_id, 'HOTPLACE', h.hotplace_id, x.memo, @u3_now - INTERVAL 1 DAY
FROM tmp_u3_people u
JOIN (
    SELECT 0 AS person_no, '산책하기 좋은 날' AS folder_name, 16 AS hot_seed, '강릉 가면 호수 쪽부터' AS memo
    UNION ALL SELECT 0, '친구랑 보고 싶은 전시', 10, '전시 하나만 정해서 보기'
    UNION ALL SELECT 3, '강릉 또 가면', 16, '광장까지 걷고 바다로'
    UNION ALL SELECT 7, '책과 골목', 18, '해 내려갈 때쯤'
) x ON x.person_no = u.person_no
JOIN bookmark_folders f ON f.user_id = u.user_id AND f.name = x.folder_name
JOIN tmp_u3_hotplaces h ON h.seed_no = x.hot_seed AND h.hotplace_id IS NOT NULL
LEFT JOIN bookmarks b ON b.folder_id = f.folder_id AND b.hotplace_id = h.hotplace_id
WHERE b.bookmark_id IS NULL;

-- 자유게시판과 장소 후기. 후기의 장소와 별점은 함께 저장한다.
CREATE TEMPORARY TABLE tmp_u3_posts (
    seed_no INT PRIMARY KEY,
    person_no INT NOT NULL,
    route_key VARCHAR(24) NULL,
    stop_seq INT NULL,
    rating TINYINT NULL,
    title VARCHAR(100) NOT NULL,
    content TEXT NOT NULL,
    board_id INT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO tmp_u3_posts (seed_no, person_no, route_key, stop_seq, rating, title, content) VALUES
( 1, 2, 'seoul_palace', 4, 5, '북촌에서 큰길보다 감고당길이 기억에 남아요',
 '골목 입구마다 걸음이 느려져서 결국 예정했던 카페는 건너뛰었어요. 정해 둔 곳을 하나 빼니 오히려 여유 있었네요.'),
( 2, 0, 'seoul_namsan', 1, 4, '남산 가기 전에 한옥 마당만 보고 왔어요',
 '날이 흐려서 높은 곳까지 안 올라가고 한옥마을에서 한 시간쯤 보냈어요. 숙소 돌아오는 길에 보니 이게 그날 제일 많이 찍은 사진이더라고요.'),
( 3, 1, 'incheon_port', 2, 5, '개항장 전시에서 본 건물을 밖에서 다시 봤어요',
 '전시 먼저 보고 나와서 지도를 펼치니 그냥 지나친 골목이 다르게 보였어요. 다음에는 건물 이름을 두어 개 적어서 가려고요.'),
( 4, 8, 'incheon_songdo', 4, 4, '송도 물가에서 일행이랑 따로 걸어 봤어요',
 '한 명은 사진 찍고 한 명은 벤치에 앉고, 마지막에 만나기로 한 게 좋았어요. 다섯 명이 늘 붙어 있을 필요 없더라고요.'),
( 5, 7, 'daejeon_science', 2, 5, '화폐박물관에서 동전 문양에 꽂혔어요',
 '어릴 때 본 동전이 전시 안에 있어서 반가웠어요. 같이 간 친구는 지폐가 더 재미있다며 따로 한참 보더라고요.'),
( 6, 4, 'daejeon_art', 1, 5, '한밭수목원에서 산책 욕심을 접은 날',
 '한 바퀴 다 보겠다는 생각을 버리고 앉을 데 보이면 앉았어요. 여행 중에 걸음 수를 덜 채워도 괜찮다는 걸 배웠네요.'),
( 7, 5, 'daegu_old', 2, 4, '대구 근대골목에서 지붕을 올려다보세요',
 '돌담만 보며 걷다가 잠깐 멈춰 위를 봤는데 건물마다 지붕 높이가 달랐어요. 돌아가는 길엔 걷는 속도가 확실히 느려졌어요.'),
( 8, 3, 'daegu_lake', 4, 4, '수성못에서 오래 기억난 건 물 위 그림자',
 '호수 전부 안 돌고 바람 덜 부는 쪽을 찾아 친구랑 얘기했어요. 그날 사진은 거의 다 물에 비친 모양뿐이네요.'),
( 9, 7, 'gwangju_yangnim', 3, 5, '양림동 고택 앞에서 길을 양보하던 풍경',
 '좁은 길이라 오가는 분들이 조금씩 비켜 섰는데 그게 마음에 남았어요. 다음에 갈 때도 작은 가방 하나만 들려고요.'),
(10, 2, 'gwangju_center', 1, 5, '광주 문화전당에서 약속 시간을 넉넉히 잡길 잘했어요',
 '친구는 먼저 나가고 저는 글을 더 읽었어요. 출구 밖에서 만날 곳을 미리 정해 두니 서로 기다리는 부담이 적었어요.'),
(11, 6, 'busan_mipo', 2, 4, '미포 쪽 철길을 끝까지 안 걸어도 좋네요',
 '송정까지 가려다가 중간에 방향을 돌렸어요. 내려오는 길에 바다 쪽이 더 잘 보여서 왕복으로 걷길 잘했다 싶었어요.'),
(12, 1, 'busan_gwangan', 4, 5, '광안리에서 민락까지 물가만 따라갔어요',
 '도착하자마자 본 바다와 조금 더 걸어서 본 바다가 달랐어요. 돌아오는 길엔 친구랑 어느 쪽 전망이 좋았는지 한참 얘기했네요.'),
(13, 4, 'ulsan_garden', 2, 5, '대숲에서는 이어폰 빼고 걷게 되더라고요',
 '바람 오면 잎 소리가 크게 들려요. 사진은 몇 장 못 찍었는데 그 소리가 또 또렷하게 기억나요.'),
(14, 5, 'ulsan_whale', 3, 4, '고래박물관에서 처음 본 고래의 크기',
 '사진으로 보던 거랑 다르더라고요. 여러 층을 다 돌고 나니 다음에 항구 다시 걸으면 보이는 게 달라질 것 같아요.'),
(15, 0, 'suwon_wall', 3, 5, '수원 방화수류정은 내려서도 한 번 보세요',
 '정자 위에서 끝인 줄 알았는데 아래쪽으로 돌아보니 물에 비친 모습이 더 좋았어요. 덕분에 다음 산책 약속이 바로 잡혔어요.'),
(16, 8, 'suwon_palace', 3, 4, '화성행궁에서 각자 제일 좋았던 마당 고르기',
 '나올 때 일행한테 물어봤더니 전부 다른 마당을 골랐어요. 설명 읽는 친구 따라 걷다 보니 저도 더 오래 보게 되네요.'),
(17, 3, 'gangneung_lake', 2, 5, '경포호를 무리해서 한 바퀴 안 돌기로 했어요',
 '광장 근처에서 물만 보고 쉴 때가 제일 좋았어요. 무거운 장비는 두고 짧게 나가도 사진은 충분히 남더라고요.'),
(18, 6, 'gangneung_old', 1, 4, '강릉에서 바다 대신 관아부터 들렀어요',
 '도심 안에 있어서 잠깐 보고 나오려다가 마당에서 시간을 더 썼어요. 오후엔 예정에 없던 작은 도서관에도 들렀고요.'),
(19, 8, 'cheongju_art', 1, 5, '청주 미술관에서 제목부터 읽고 그림 보기',
 '평소에는 그림부터 보는데 이번엔 작품 제목이 궁금해서 바꿔 봤어요. 같이 간 친구는 반대로 끝까지 안 읽는 편이라 얘깃거리가 생겼어요.'),
(20, 1, 'cheongju_fort', 2, 4, '상당산성에서는 돌아올 힘부터 남겨 둬요',
 '오를 때 신나게 걸었더니 내려올 땐 무릎이 신경 쓰이더라고요. 다음엔 처음부터 짧은 구간을 정해서 나설래요.'),
(21, 5, 'gyeongju_center', 4, 5, '월정교에서 돌아갈 길을 일부러 바꿨어요',
 '같은 길을 돌아오는 대신 물가 건너편으로 가니 다리 모양이 다르게 보여요. 이날은 해 지기 전에 다녀와도 만족했어요.'),
(22, 7, 'jeonju_river', 4, 5, '전주 한벽당에 앉아 있던 시간이 좋았어요',
 '한옥마을 골목에서 걸음이 빨라졌는데 물소리 들으면서 다시 느려졌어요. 한 곳 빼고 여기 더 있자고 한 친구 말 듣길 잘했어요.'),
(23, 2, NULL, NULL, NULL, '여행 끝날 때 서로 사진 몇 장씩 골라 줘요',
 '앨범 통째로 보내면 고르기 힘들어서 이번엔 친구 사진 중 세 장씩만 골라 줬어요. 제가 무심코 찍은 장면을 친구가 제일 좋아하니 신기했네요.'),
(24, 4, NULL, NULL, NULL, '비 오는 날 일정표에 빈칸 하나가 살렸어요',
 '실외 일정 두 군데가 미뤄졌어요. 빈칸에 대체 장소를 두고 나머지는 그대로 따라갔더니 계획을 다 다시 짤 필요가 없었네요.');

INSERT INTO tmp_u3_posts (seed_no, person_no, route_key, stop_seq, rating, title, content) VALUES
(25, 3, 'jeju_gujwa_west', 1, 5, '제주 비자림에서는 걸음을 늦추게 돼요',
 '아침에 들어가니 잎 사이로 빛이 조금씩 들었어요. 바다 먼저 갈까 했는데 숲에 한 시간쯤 머문 덕에 하루가 여유로웠어요.'),
(26, 1, 'yeosu_odongdo', 4, 5, '여수 오동도는 등대까지 걸어 보길 잘했어요',
 '방파제에서는 바람이 셌는데 섬에 들어서니 나무 사이 길이 조용했어요. 등대에서 내려와 보니 방금 걸어 온 항구 쪽이 한눈에 보였어요.');

DELETE p FROM tmp_u3_posts p
LEFT JOIN tmp_u3_people u ON u.person_no = p.person_no
LEFT JOIN tmp_u3_stops s ON s.route_key = p.route_key AND s.seq = p.stop_seq
WHERE u.person_no IS NULL OR (p.route_key IS NOT NULL AND s.attraction_no IS NULL)
   OR EXISTS (SELECT 1 FROM boards b WHERE b.user_id = u.user_id AND b.title = p.title);

INSERT INTO boards (user_id, title, content, rating, hit, engaged_hit, created_at)
SELECT u.user_id, p.title, p.content, p.rating, 12 + MOD(p.seed_no * 7, 90), 5 + MOD(p.seed_no * 7, 90) DIV 2,
       @u3_now - INTERVAL (28 - p.seed_no) DAY
FROM tmp_u3_posts p JOIN tmp_u3_people u ON u.person_no = p.person_no
ORDER BY p.seed_no;

UPDATE tmp_u3_posts p
JOIN tmp_u3_people u ON u.person_no = p.person_no
JOIN boards b ON b.user_id = u.user_id AND b.title = p.title
SET p.board_id = b.board_id;

INSERT INTO board_places (board_id, attraction_no)
SELECT p.board_id, s.attraction_no
FROM tmp_u3_posts p JOIN tmp_u3_stops s ON s.route_key = p.route_key AND s.seq = p.stop_seq;

INSERT INTO comments (board_id, user_id, content, created_at)
SELECT p.board_id, u.user_id, c.content, b.created_at + INTERVAL c.after_hours HOUR
FROM (
    SELECT 1 AS seed_no, 0 AS person_no, 1 AS after_hours, '감고당길은 지도보다 천천히 보면 더 재미있더라고요.' AS content
    UNION ALL SELECT 1, 5, 2, '카페를 빼도 아쉽지 않은 날이라니 다음 서울 일정에 넣었어요.'
    UNION ALL SELECT 1, 7, 3, '골목에서 나란히 막지 않게 한 줄로 걷는 것도 좋았어요.'
    UNION ALL SELECT 1, 2, 4, '맞아요. 공간 좁을 땐 사진도 길 비켜서 찍었어요.'
    UNION ALL SELECT 2, 2, 1, '안개가 끼면 올라가려던 마음도 오히려 가라앉죠.'
    UNION ALL SELECT 2, 4, 2, '한옥이랑 흐린 하늘 조합 좋네요. 저도 구름 낀 날이 기억에 남아요.'
    UNION ALL SELECT 2, 6, 3, '남산에서 덜 걷는 코스 찾고 있었는데 참고할게요.'
    UNION ALL SELECT 2, 0, 4, '마당만 보고 나와도 사진은 충분했어요.'
    UNION ALL SELECT 3, 3, 1, '전시 먼저 보고 걷는 순서라니 생각 못 했어요.'
    UNION ALL SELECT 3, 8, 2, '나오기 전에 지도에 점 두세 개 찍어 두면 놓치지 않겠네요.'
    UNION ALL SELECT 3, 0, 3, '저는 밖만 걸었는데 다음엔 건물 안도 살펴볼래요.'
    UNION ALL SELECT 3, 1, 4, '예전 사진 속 방향으로 서 보는 게 제일 재밌었어요.'
    UNION ALL SELECT 4, 1, 1, '저희도 마지막에 만날 벤치 정해 두니까 덜 피곤했어요.'
    UNION ALL SELECT 4, 7, 2, '풍경을 보는 시간이 사람마다 달라서 그 방법이 맞는 것 같네요.'
    UNION ALL SELECT 4, 2, 3, '그쪽에서 문자박물관까지 같이 걷기 괜찮았어요?'
    UNION ALL SELECT 4, 8, 4, '저희는 박물관 앞에서 합류했어요. 호수 반 바퀴는 따로 걸었고요.'
    UNION ALL SELECT 5, 8, 1, '동전 도안은 확대해서 봐야 다른 게 눈에 들어오더라고요.'
    UNION ALL SELECT 5, 0, 2, '아이랑 가면 비슷한 무늬 찾기 해 봐야겠어요.'
    UNION ALL SELECT 5, 5, 3, '지폐 색 변천에 관심 있는데 친구분 얘기도 궁금하네요.'
    UNION ALL SELECT 5, 7, 4, '다 보고 나와서 지갑 열어 본 사람이 저뿐이 아니었네요.'
    UNION ALL SELECT 6, 3, 1, '수목원은 정해 둔 길을 잊어도 좋은 곳 같아요.'
    UNION ALL SELECT 6, 2, 2, '앉아서 찍은 사진이 오히려 더 많을 때도 있어요.'
    UNION ALL SELECT 6, 8, 3, '다음에 대전 가면 운동화에 가벼운 가방만 챙겨야겠네요.'
    UNION ALL SELECT 6, 4, 4, '저희도 큰 가방 놓고 간 게 잘한 일이었어요.'
    UNION ALL SELECT 7, 2, 1, '골목 돌며 위를 올려다보라는 팁 적어 뒀어요.'
    UNION ALL SELECT 7, 3, 2, '건물 사이에 하늘이 얼마나 보이는지 비교하는 것도 좋아요.'
    UNION ALL SELECT 7, 6, 3, '언덕이 힘들까 걱정했는데 중간에 쉬면서 가면 되겠네요.'
    UNION ALL SELECT 7, 5, 4, '걷다 멈다를 반복해도 전혀 늦는 느낌이 없었어요.'
    UNION ALL SELECT 8, 6, 1, '물 위 그림자만 모아 둔 앨범 멋지겠어요.'
    UNION ALL SELECT 8, 4, 2, '저는 호수에서 모자 날아갈까 봐 줄 달린 걸 가져가요.'
    UNION ALL SELECT 8, 1, 3, '한 바퀴가 꼭 목표일 필요는 없다는 말에 공감해요.'
    UNION ALL SELECT 8, 3, 4, '반도 못 돌았는데 친구랑 얘기는 제일 길게 했어요.'
    UNION ALL SELECT 9, 0, 1, '작은 가방 이야기 좋네요. 주말 가기 전에 기억해 둘게요.'
    UNION ALL SELECT 9, 8, 2, '주택이 있는 골목은 천천히 조용히 쓰는 게 좋더라고요.'
    UNION ALL SELECT 9, 2, 3, '저도 길 비켜 드렸다가 처마를 더 자세히 본 기억이 나요.'
    UNION ALL SELECT 9, 7, 4, '관람객만 쓰는 길이 아니니까 더 기억에 남았어요.'
    UNION ALL SELECT 10, 7, 1, '관람 뒤 만날 곳에서 각자 재밌었던 거 얘기하면 시간 잘 가죠.'
    UNION ALL SELECT 10, 3, 2, '저도 안내 글 많이 읽는 편이라 일행 먼저 보내요.'
    UNION ALL SELECT 10, 5, 3, '멀리서 기다리는 것보다 같은 광장 안에서 만나는 게 편해요.'
    UNION ALL SELECT 10, 2, 4, '다음에는 만나서 각자 고른 작품을 한 문장으로 설명해 보려고요.'
    UNION ALL SELECT 11, 3, 1, '저는 되돌아갈 때 빛 방향이 바뀌는 게 좋았어요.'
    UNION ALL SELECT 11, 8, 2, '바다 바라보는 쪽으로 돌아오는 재미가 있네요.'
    UNION ALL SELECT 11, 1, 3, '편도만 생각했는데 왕복이 또 다른 코스일 수 있겠어요.'
    UNION ALL SELECT 11, 6, 4, '그날은 종점 욕심 내려놓고 돌아온 게 신의 한 수였죠.'
    UNION ALL SELECT 12, 6, 1, '민락 쪽에 서면 다리 모양이 달라 보여서 또 찍게 돼요.'
    UNION ALL SELECT 12, 0, 2, '마지막에 앉아서 찍은 컷이 저는 늘 제일 좋아요.'
    UNION ALL SELECT 12, 4, 3, '광안리 동선 짜는 중인데 한쪽 방향으로만 걸어 봐야겠어요.'
    UNION ALL SELECT 12, 1, 4, '돌아올 때는 바닷길 말고 골목을 택해도 재밌어요.'
    UNION ALL SELECT 13, 3, 1, '저도 대숲에서는 바람 오기만 기다리게 돼요.'
    UNION ALL SELECT 13, 2, 2, '영상 대신 목소리 메모 앱으로 소리만 담아도 좋겠어요.'
    UNION ALL SELECT 13, 7, 3, '사진을 안 찍어도 기억에 남는 산책이네요.'
    UNION ALL SELECT 13, 4, 4, '네, 멈춰 있으니 걷는 사람이 지나가는 소리도 들렸어요.'
    UNION ALL SELECT 14, 6, 1, '고래 전시 보고 바다 나가면 기분이 좀 특별하죠.'
    UNION ALL SELECT 14, 4, 2, '짧게 들를 생각이었는데 저도 넋 놓고 보게 됐어요.'
    UNION ALL SELECT 14, 1, 3, '같이 가는 조카가 좋아할 것 같아서 일단 저장했어요.'
    UNION ALL SELECT 14, 5, 4, '실내에 있다가 나왔을 때 바닷바람도 좋더라고요.'
    UNION ALL SELECT 15, 2, 1, '위에서 보는 걸로만 일정에 적었는데 메모 하나 늘었어요.'
    UNION ALL SELECT 15, 1, 2, '같은 정자를 두 방향에서 봤다는 게 좋네요.'
    UNION ALL SELECT 15, 8, 3, '물가가 젖은 날에는 내려가는 길을 보고 결정하면 좋겠어요.'
    UNION ALL SELECT 15, 0, 4, '저는 일부러 속도를 늦춰서 물가를 한 번 더 봤어요.'
    UNION ALL SELECT 16, 5, 1, '나오면서 마당 투표하는 거 다른 궁에서도 해 보고 싶네요.'
    UNION ALL SELECT 16, 7, 2, '저는 설명 들으면 장소가 훨씬 생생해지는 편이에요.'
    UNION ALL SELECT 16, 2, 3, '각자 고른 이유 들으면 놓친 디테일도 알 수 있겠어요.'
    UNION ALL SELECT 16, 8, 4, '친구는 제가 그냥 지나친 나무가 제일 좋았대요.'
    UNION ALL SELECT 17, 5, 1, '호수 일정이 길면 바다에서 지치는데 딱 좋네요.'
    UNION ALL SELECT 17, 0, 2, '경포호 갈 때 지도에 광장만 찍어 두려고요.'
    UNION ALL SELECT 17, 1, 3, '바람 없을 때는 물에 비친 풍경이 좋았던 기억이 있어요.'
    UNION ALL SELECT 17, 3, 4, '짧게 걸으니 숙소 돌아와서도 다리가 편했어요.'
    UNION ALL SELECT 18, 3, 1, '저도 첫날에 시내 먼저 보면 강릉이 다르게 기억되더라고요.'
    UNION ALL SELECT 18, 7, 2, '작은 도서관에 들르다니 알찬 오후네요.'
    UNION ALL SELECT 18, 8, 3, '관아 마당에서 서성이는 시간이 의외로 길어져요.'
    UNION ALL SELECT 18, 6, 4, '나오고 나니 계획표보다 걷던 길을 더 많이 기억하게 됐어요.'
    UNION ALL SELECT 19, 7, 1, '저는 작품 제목 나중에 맞히는 쪽이라 친구분이랑 비슷해요.'
    UNION ALL SELECT 19, 6, 2, '다 같이 갔다가 만나면 서로 보고 온 게 달라 재밌죠.'
    UNION ALL SELECT 19, 4, 3, '평소엔 빨리 보고 지나가는데 다음에는 한 곳만 오래 서 볼게요.'
    UNION ALL SELECT 19, 8, 4, '한 작품에 오래 있어도 양보할 사람이 없으면 부담이 덜하더라고요.'
    UNION ALL SELECT 20, 8, 1, '산성에서 쉬는 지점도 미리 찍어 두고 가요.'
    UNION ALL SELECT 20, 5, 2, '고개 하나만 넘고 돌아와도 풍경은 충분히 달라요.'
    UNION ALL SELECT 20, 3, 3, '올라간 힘보다 내려올 힘 남긴다는 말 기억해 둘게요.'
    UNION ALL SELECT 20, 1, 4, '그날은 급히 내려오느라 마지막 사진이 흔들렸더라고요.'
    UNION ALL SELECT 21, 6, 1, '경주에서 저녁 일정 없을 때 이렇게 걸어도 좋겠어요.'
    UNION ALL SELECT 21, 0, 2, '다리 안쪽만 올라가 봤는데 반대쪽에서 보고 싶네요.'
    UNION ALL SELECT 21, 8, 3, '귀갓길에 이미 걸었던 길을 조금 바꾸면 여행이 더 긴 느낌이에요.'
    UNION ALL SELECT 21, 5, 4, '맞아요. 나란히 걷다 돌아보면 다른 장면 하나가 더 생겨요.'
    UNION ALL SELECT 22, 3, 1, '저는 천변에서 걷다가 의외로 한참 말이 없었어요.'
    UNION ALL SELECT 22, 2, 2, '시간표에 그냥 앉아 있기 넣어 둘래요.'
    UNION ALL SELECT 22, 6, 3, '탐방보다 쉬는 시간이 남는 날이 있죠. 느낌이 좋네요.'
    UNION ALL SELECT 22, 7, 4, '갔다 온 뒤 얘기했더니 일행도 거기가 제일 좋았대요.'
    UNION ALL SELECT 23, 0, 1, '정작 셀카보다 옆모습 사진을 오래 간직하게 돼요.'
    UNION ALL SELECT 23, 6, 2, '저도 세 장씩 부탁하면 부담 없이 골라 줄 수 있겠어요.'
    UNION ALL SELECT 23, 5, 3, '각자 앨범에서 같은 순간 다른 각도 찾기도 재미있어요.'
    UNION ALL SELECT 23, 2, 4, '한 장은 사진 대신 같이 본 거리의 짧은 영상으로 줬어요.'
    UNION ALL SELECT 24, 8, 1, '빈칸에 예비 장소 하나만 넣는 거 좋네요.'
    UNION ALL SELECT 24, 1, 2, '전에는 빈 시간이 아까워 꽉 채웠는데 이제 조금씩 남겨요.'
    UNION ALL SELECT 24, 7, 3, '갑자기 비 오면 이동 짧은 곳을 붙여 두는 편이에요.'
    UNION ALL SELECT 24, 4, 4, '우산 펴고 가방 정리하는 시간까지 벌어서 다행이었어요.'
) c
JOIN tmp_u3_posts p ON p.seed_no = c.seed_no
JOIN tmp_u3_people u ON u.person_no = c.person_no
JOIN boards b ON b.board_id = p.board_id
ORDER BY p.seed_no, c.after_hours;

-- 공지와 QnA 답변 작성자는 관리자 계정을 확인한다.
INSERT INTO notices (user_id, title, content, pinned, hit, engaged_hit, created_at)
SELECT m.user_id, n.title, n.content, n.pinned, n.hit, n.hit DIV 2, @u3_now - INTERVAL n.days_ago DAY
FROM members m
JOIN (
    SELECT '공개 여행 계획을 둘러보는 방법' AS title,
           '여행 계획 목록에서 최신·조회·좋아요 순으로 정렬할 수 있어요. 홈의 운영자 추천에는 여행 기간과 동선이 다른 코스를 함께 모아 뒀어요. 낯선 동네라면 날짜별 장소부터 살펴보세요.' AS content,
           1 AS pinned, 97 AS hit, 3 AS days_ago
    UNION ALL SELECT '여행방에서 날짜와 계획안을 같이 맞춰 보세요',
           '먼저 갈 수 있는 날을 체크하고 여행 날짜를 정해요. 찜에 갈 곳을 모은 뒤 계획안에 투표할 수 있어요. 계획안이 확정되면 각자 개인 계획으로 가져갈 수 있어요.',
           0, 54, 8
) n ON TRUE
LEFT JOIN notices x ON x.user_id = m.user_id AND x.title = n.title
WHERE m.user_id = 'admin' AND m.role = 'ADMIN' AND x.notice_id IS NULL
ORDER BY n.days_ago DESC;

CREATE TEMPORARY TABLE tmp_u3_questions (
    seed_no INT PRIMARY KEY,
    person_no INT NOT NULL,
    title VARCHAR(100) NOT NULL,
    content TEXT NOT NULL,
    secret TINYINT NOT NULL,
    answer TEXT NULL,
    qna_id INT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO tmp_u3_questions (seed_no, person_no, title, content, secret, answer) VALUES
(1, 0, '여행방에서 확정한 계획을 제 목록에서도 보고 싶어요',
 '방에서 투표까지 끝냈는데 방을 나와서도 일정을 참고하고 싶어요. 제 계획으로 가져올 수 있나요?', 0,
 '확정된 방의 계획안 탭에서 개인 계획으로 가져올 수 있어요. 가져온 일정은 내 여행 계획에서 다시 열 수 있어요.'),
(2, 1, '목적지가 정해지기 전에도 가능한 날짜를 올릴 수 있나요?',
 '친구들이랑 어느 동네로 갈지 아직 못 정했는데 주말 일정부터 맞춰 보고 싶어요.', 0,
 '가능해요. 방장이나 공동 방장이 날짜 후보 기간을 열면 멤버가 가능한 날을 고를 수 있어요. 장소는 나중에 여행방 찜에 모아 보세요.'),
(3, 3, '계획 준비물에 종류를 적어도 되나요?',
 '옷하고 서류를 따로 표시하고 싶어요. 체크할 항목이 많을 때 빨리 찾는 방법이 있을까요?', 0,
 '준비물 항목을 추가할 때 종류를 함께 적을 수 있어요. 예를 들어 겉옷에는 의류, 일정표에는 서류처럼 적어 두면 돼요.'),
(4, 2, '친구 요청을 보낸 사람을 어디서 확인하나요?',
 '요청을 한 번 보낸 것 같은데 다시 보이길래 제가 뭘 눌렀는지 확인하고 싶어요.', 0,
 '친구 화면의 보낸 요청에서 상대를 확인해 주세요. 상대가 수락한 뒤에는 친구 목록으로 옮겨가요.'),
(5, 8, '함께 고른 계획안과 제가 가져온 사본을 구분하고 싶어요',
 '사본 제목을 바꾸면 여행방의 원래 제목도 같이 바뀌는지 궁금해요.', 0,
 '개인 계획으로 가져온 뒤에 바꾸는 제목은 내 사본에 저장돼요. 여행방의 확정 계획안은 그대로 확인할 수 있어요.'),
(6, 5, '비공개 질문에 답이 달렸는지 어디서 보나요?',
 '목록이 길어져서 제가 쓴 글로 바로 이동할 수 있는지 궁금해요.', 1,
 '답변이 등록되면 내 알림의 답변 항목에서 질문으로 이동할 수 있어요. 로그인한 상태에서 질문을 열어 주세요.'),
(7, 6, '휴대폰에서 계획 목록을 볼 때 순서가 달라 보여요',
 '같은 계정으로 열었는데 전에 저장한 계획이 위에 있어요. 어떤 기준인지 알고 싶어요.', 0, NULL),
(8, 7, '받은 알림에서 열던 여행방이 목록에 안 보여요',
 '제가 전에 참여했던 방인데 지금은 열리지 않아요. 확인할 수 있는 화면이 있나요?', 1, NULL);

DELETE q FROM tmp_u3_questions q
LEFT JOIN tmp_u3_people u ON u.person_no = q.person_no
WHERE u.person_no IS NULL
   OR EXISTS (SELECT 1 FROM qna_questions x WHERE x.user_id = u.user_id AND x.title = q.title);

INSERT INTO qna_questions (user_id, title, content, is_secret, hit, engaged_hit, created_at)
SELECT u.user_id, q.title, q.content, q.secret, 13 + q.seed_no * 4, 6 + q.seed_no * 2,
       @u3_now - INTERVAL (12 - q.seed_no) DAY
FROM tmp_u3_questions q JOIN tmp_u3_people u ON u.person_no = q.person_no
ORDER BY q.seed_no;

UPDATE tmp_u3_questions q
JOIN tmp_u3_people u ON u.person_no = q.person_no
JOIN qna_questions x ON x.user_id = u.user_id AND x.title = q.title
SET q.qna_id = x.qna_id;

INSERT INTO qna_answers (qna_id, user_id, content, created_at)
SELECT q.qna_id, m.user_id, q.answer, x.created_at + INTERVAL 7 HOUR
FROM tmp_u3_questions q
JOIN qna_questions x ON x.qna_id = q.qna_id
JOIN members m ON m.user_id = 'admin' AND m.role = 'ADMIN'
WHERE q.answer IS NOT NULL;

-- 정렬된 양끝 아이디와 실제 요청자를 저장한다.
INSERT INTO friendships (user_lo, user_hi, requester_id, status, created_at, accepted_at)
SELECT LEAST(a.user_id, b.user_id), GREATEST(a.user_id, b.user_id), a.user_id,
       f.status, @u3_now - INTERVAL f.days_ago DAY,
       IF(f.status = 'ACCEPTED', @u3_now - INTERVAL (f.days_ago - 1) DAY, NULL)
FROM (
    SELECT 'ssafy' AS sender, 'pinestep' AS recipient, 'ACCEPTED' AS status, 16 AS days_ago
    UNION ALL SELECT 'archhunter', 'ssafy', 'ACCEPTED', 20
    UNION ALL SELECT 'jettywalk', 'ssafy', 'PENDING', 2
    UNION ALL SELECT 'ssafy', 'spinetrip', 'PENDING', 3
    UNION ALL SELECT 'archhunter', 'windowseat', 'ACCEPTED', 19
    UNION ALL SELECT 'pinestep', 'postpencil', 'ACCEPTED', 14
    UNION ALL SELECT 'puddleday', 'cloudroom', 'ACCEPTED', 12
    UNION ALL SELECT 'jettywalk', 'windowseat', 'ACCEPTED', 13
) f
JOIN members a ON a.user_id = f.sender AND a.role = 'USER'
    AND (a.user_id = 'ssafy' OR (a.email_id = a.user_id AND a.email_domain = 'ssafy.com'))
JOIN members b ON b.user_id = f.recipient AND b.role = 'USER'
    AND (b.user_id = 'ssafy' OR (b.email_id = b.user_id AND b.email_domain = 'ssafy.com'))
LEFT JOIN friendships x ON x.user_lo = LEAST(a.user_id, b.user_id) AND x.user_hi = GREATEST(a.user_id, b.user_id)
WHERE x.user_lo IS NULL;

-- 질문 순서와 방향은 TasteQuestions의 1번 세트를 따른다.
INSERT INTO user_tastes (user_id, question_set, answers, pace, active, nature, food, culture, budget, updated_at)
SELECT u.user_id, 1, t.answers,
       50 * (CASE SUBSTRING(t.answers,  1, 1) WHEN 'A' THEN  1 WHEN 'B' THEN -1 ELSE 0 END
           + CASE SUBSTRING(t.answers,  7, 1) WHEN 'B' THEN  1 WHEN 'A' THEN -1 ELSE 0 END),
       50 * (CASE SUBSTRING(t.answers,  2, 1) WHEN 'A' THEN  1 WHEN 'B' THEN -1 ELSE 0 END
           + CASE SUBSTRING(t.answers,  8, 1) WHEN 'B' THEN  1 WHEN 'A' THEN -1 ELSE 0 END),
       50 * (CASE SUBSTRING(t.answers,  3, 1) WHEN 'A' THEN  1 WHEN 'B' THEN -1 ELSE 0 END
           + CASE SUBSTRING(t.answers,  9, 1) WHEN 'B' THEN  1 WHEN 'A' THEN -1 ELSE 0 END),
       50 * (CASE SUBSTRING(t.answers,  4, 1) WHEN 'A' THEN  1 WHEN 'B' THEN -1 ELSE 0 END
           + CASE SUBSTRING(t.answers, 10, 1) WHEN 'B' THEN  1 WHEN 'A' THEN -1 ELSE 0 END),
       50 * (CASE SUBSTRING(t.answers,  5, 1) WHEN 'A' THEN  1 WHEN 'B' THEN -1 ELSE 0 END
           + CASE SUBSTRING(t.answers, 11, 1) WHEN 'B' THEN  1 WHEN 'A' THEN -1 ELSE 0 END),
       50 * (CASE SUBSTRING(t.answers,  6, 1) WHEN 'B' THEN  1 WHEN 'A' THEN -1 ELSE 0 END
           + CASE SUBSTRING(t.answers, 12, 1) WHEN 'A' THEN  1 WHEN 'B' THEN -1 ELSE 0 END),
       @u3_now - INTERVAL (u.person_no + 1) DAY
FROM tmp_u3_people u
JOIN (
    SELECT 0 AS person_no, 'BBAAAABBBABB' AS answers
    UNION ALL SELECT 1, 'ABA-BBABBAAB'
    UNION ALL SELECT 2, 'BBBAAAABABBB'
    UNION ALL SELECT 3, 'AAABAABBBABA'
    UNION ALL SELECT 4, 'BBABBBABBAAA'
    UNION ALL SELECT 5, 'ABBBABBAABBA'
    UNION ALL SELECT 6, 'BAAABBAABBAA'
    UNION ALL SELECT 7, 'BBBAAAAAABBB'
    UNION ALL SELECT 8, 'BAA-ABBBAABB'
) t ON t.person_no = u.person_no
LEFT JOIN user_tastes x ON x.user_id = u.user_id
WHERE x.user_id IS NULL;

-- 첫 실행 때 만든 시연 회원의 가입일을 기준으로 로그 시각을 고정한다.
CREATE TEMPORARY TABLE tmp_u3_interest (
    created_at DATETIME NOT NULL,
    sido_code INT NOT NULL,
    source VARCHAR(10) NOT NULL,
    PRIMARY KEY (created_at, sido_code, source)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO tmp_u3_interest (sido_code, source, created_at)
WITH RECURSIVE nums (n) AS (
    SELECT 1
    UNION ALL
    SELECT n + 1 FROM nums WHERE n < 360
),
samples AS (
    SELECT n, MOD(n * 137, 360) AS bucket FROM nums
)
SELECT s.sido_code,
       CASE WHEN MOD(x.n, 7) < 2 THEN 'PLAN' WHEN MOD(x.n, 7) < 5 THEN 'SEARCH' ELSE 'VIEW' END,
       m.join_date + INTERVAL 60 DAY - INTERVAL MOD(x.n * 137, 43200) MINUTE
FROM samples x
JOIN tmp_u3_people u ON u.person_no = 2
JOIN members m ON m.user_id = u.user_id
JOIN sidos s ON s.sido_code = CASE
    WHEN x.bucket < 63 THEN 32
    WHEN x.bucket < 116 THEN 6
    WHEN x.bucket < 165 THEN 1
    WHEN x.bucket < 207 THEN 35
    WHEN x.bucket < 244 THEN 37
    WHEN x.bucket < 274 THEN 2
    WHEN x.bucket < 299 THEN 31
    WHEN x.bucket < 320 THEN 3
    WHEN x.bucket < 335 THEN 4
    WHEN x.bucket < 347 THEN 5
    WHEN x.bucket < 355 THEN 7
    ELSE 33
END;

INSERT INTO region_interest_logs (sido_code, source, created_at)
SELECT x.sido_code, x.source, x.created_at
FROM tmp_u3_interest x
LEFT JOIN region_interest_logs l ON l.created_at = x.created_at AND l.sido_code = x.sido_code
    AND l.source = x.source AND l.gugun_code IS NULL
WHERE x.created_at BETWEEN @u3_now - INTERVAL 30 DAY AND @u3_now
  AND l.log_id IS NULL;

-- 방 1은 날짜 조율 중, 방 2는 날짜가 정해져 투표 중, 방 3은 계획안 확정 후 정산 중.
INSERT INTO trip_rooms (room_id, owner_id, title, invite_token, status, date_window_start, date_window_end,
                        trip_start, trip_end, budget_per_person, created_at, updated_at, activity_at)
SELECT r.room_id, u.user_id, r.title, LOWER(HEX(RANDOM_BYTES(24))), 'PLANNING',
       @u3_today + INTERVAL r.window_from DAY, @u3_today + INTERVAL r.window_to DAY,
       @u3_today + INTERVAL r.trip_from DAY, @u3_today + INTERVAL (r.trip_from + 1) DAY, r.budget,
       @u3_now - INTERVAL r.days_ago DAY, @u3_now - INTERVAL 35 MINUTE, @u3_now - INTERVAL 35 MINUTE
FROM tmp_u3_rooms r JOIN tmp_u3_people u ON u.person_no = r.owner_no
ORDER BY r.room_no;

INSERT INTO trip_room_members (room_id, user_id, role, joined_at, last_seen_at)
SELECT r.room_id, u.user_id, x.role, @u3_now - INTERVAL r.days_ago DAY + INTERVAL x.seq MINUTE,
       IF(u.person_no = 0 AND r.room_no = 1, TIMESTAMP(@u3_today - INTERVAL 1 DAY) + INTERVAL 18 HOUR, @u3_now - INTERVAL 40 MINUTE)
FROM tmp_u3_rooms r
JOIN (
    SELECT 1 AS room_no, 1 AS seq, 1 AS person_no, 'OWNER' AS role
    UNION ALL SELECT 1, 2, 0, 'EDITOR'
    UNION ALL SELECT 1, 3, 2, 'EDITOR'
    UNION ALL SELECT 1, 4, 4, 'EDITOR'
    UNION ALL SELECT 2, 1, 3, 'OWNER'
    UNION ALL SELECT 2, 2, 0, 'MANAGER'
    UNION ALL SELECT 2, 3, 2, 'EDITOR'
    UNION ALL SELECT 2, 4, 7, 'EDITOR'
    UNION ALL SELECT 2, 5, 8, 'EDITOR'
    UNION ALL SELECT 3, 1, 5, 'OWNER'
    UNION ALL SELECT 3, 2, 6, 'MANAGER'
    UNION ALL SELECT 3, 3, 0, 'EDITOR'
    UNION ALL SELECT 3, 4, 1, 'EDITOR'
    UNION ALL SELECT 3, 5, 4, 'EDITOR'
) x ON x.room_no = r.room_no
JOIN tmp_u3_people u ON u.person_no = x.person_no;

INSERT INTO room_available_dates (room_id, user_id, day)
WITH RECURSIVE offsets (day_offset) AS (
    SELECT 0
    UNION ALL
    SELECT day_offset + 1 FROM offsets WHERE day_offset < 8
)
SELECT r.room_id, m.user_id, @u3_today + INTERVAL (r.window_from + d.day_offset) DAY
FROM tmp_u3_rooms r
JOIN trip_room_members m ON m.room_id = r.room_id
JOIN tmp_u3_people u ON u.user_id = m.user_id
JOIN offsets d ON r.window_from + d.day_offset <= r.window_to
WHERE (r.room_no = 1 AND (d.day_offset = 3 OR MOD(d.day_offset + u.person_no, 4) = 0))
   OR (r.room_no > 1 AND (r.window_from + d.day_offset IN (r.trip_from, r.trip_from + 1)
                         OR MOD(d.day_offset + u.person_no, 5) = 0));

INSERT INTO room_messages (room_id, user_id, kind, content, created_at)
SELECT r.room_id, m.user_id, IF(x.person_no IS NULL, 'SYSTEM', 'USER'), x.content,
       -- 진행 중인 방은 어제까지 2·5일 동안 낮 시간에, 다녀온 방(3)은 여행일(8·7일 전)에 맞춘다
       IF(r.room_no = 3,
          TIMESTAMP(@u3_today - INTERVAL ELT(x.seq, 21,19,18,17,16,14,13,8,8,8,7,7,7,7,6,4) DAY,
                    ELT(x.seq, '12:10','19:40','20:05','21:12','12:35','19:20','19:24','10:05','15:30','20:10',
                               '11:20','16:40','18:05','21:15','12:30','20:20')),
          TIMESTAMP(@u3_today - INTERVAL 1 DAY) - INTERVAL FLOOR((16 - x.seq) * d.days / 16) DAY
              + INTERVAL ROUND(620 + (1 - MOD((16 - x.seq) * d.days / 16, 1)) * 640 + MOD(x.seq * 7, 9)) MINUTE)
FROM tmp_u3_rooms r
JOIN (SELECT 1 AS room_no, 2 AS days UNION ALL SELECT 2, 5 UNION ALL SELECT 3, 0) d ON d.room_no = r.room_no
JOIN (
    SELECT 1 AS room_no,  1 AS seq, 1 AS person_no, '다음 달에 월미도 같이 갈래요? 후보 날짜 열어 뒀어요.' AS content
    UNION ALL SELECT 1,  2, 0, '오 좋아요. 저는 평일 저녁보다 쉬는 날이 편해요.'
    UNION ALL SELECT 1,  3, 2, '토요일 오전은 가능할 것 같아요. 일요일은 조금 애매하고요.'
    UNION ALL SELECT 1,  4, 4, '저는 반대예요. 토요일은 근무가 들어올 수도 있어요.'
    UNION ALL SELECT 1,  5, NULL, '날짜 후보 기간을 등록했어요.'
    UNION ALL SELECT 1,  6, 1, '가능한 날 두세 개씩 체크해 주세요. 겹치는지 한번 볼게요.'
    UNION ALL SELECT 1,  7, 0, '달력에 표시했어요. 퇴근 뒤에 변동 있으면 다시 알려 드릴게요.'
    UNION ALL SELECT 1,  8, 2, '배 타는 일정까지 잡는 거예요? 저는 일단 걷는 게 좋아요.'
    UNION ALL SELECT 1,  9, 1, '저도 바닷가 걷는 쪽에 한 표요. 날짜부터 정하죠.'
    UNION ALL SELECT 1, 10, 4, '교대 시간이 금요일쯤 나온대요. 확인하면 한 칸 더 누를게요.'
    UNION ALL SELECT 1, 11, 0, '점심 먹고 만나면 저는 오전 볼일도 볼 수 있어요.'
    UNION ALL SELECT 1, 12, 2, '인천역에서 만날지 월미도에서 만날지도 나중에 골라 봐요.'
    UNION ALL SELECT 1, 13, 1, '일단 늦게 오는 사람도 합류하기 쉬운 곳으로 생각해 볼게요.'
    UNION ALL SELECT 1, 14, 4, '바람 세면 실내에서 잠깐 들를 데도 찾고 싶어요.'
    UNION ALL SELECT 1, 15, 0, '비 오는 경우만 따로 체크해 두면 당일에 편하겠어요.'
    UNION ALL SELECT 1, 16, 2, '아직 못 고른 날짜는 저녁에 확인해서 올릴게요.'
    UNION ALL SELECT 2,  1, 3, '날짜 이틀로 맞췄어요. 경포 갈지 시내부터 갈지 정해 봐요.'
    UNION ALL SELECT 2,  2, 0, '기차에서 내리는 날에 바로 시내 쪽이면 덜 움직일 것 같아요.'
    UNION ALL SELECT 2,  3, 7, '저는 이번에 바다를 더 오래 보고 싶었어요. 안목도 찜했어요.'
    UNION ALL SELECT 2,  4, 8, '경포호는 무리해서 다 돌지 않는 거죠?'
    UNION ALL SELECT 2,  5, 2, '네, 광장까지만 걸어도 좋을 것 같아요.'
    UNION ALL SELECT 2,  6, 3, '경포랑 안목으로 묶은 계획안 하나 올렸어요.'
    UNION ALL SELECT 2,  7, 0, '시내를 먼저 걷는 안도 만들어 봤어요. 출발 시간만 보세요.'
    UNION ALL SELECT 2,  8, 7, '두 안 다 경포에 가네요. 저는 바다를 양일로 나눈 쪽!'
    UNION ALL SELECT 2,  9, 8, '장소 찜 목록에 관아도 하나 담았어요.'
    UNION ALL SELECT 2, 10, 2, '기차 시간 보고 늦게 출발하면 시내부터 가는 안이 나을 듯해요.'
    UNION ALL SELECT 2, 11, 3, '좋아요도 눌러 주면 어디에서 오래 볼지 정하기 편할 것 같아요.'
    UNION ALL SELECT 2, 12, 0, '숙소 예약금은 일단 제가 기록해 뒀어요.'
    UNION ALL SELECT 2, 13, 7, '숙소에서 경포까지 어떻게 갈지는 나중에 얘기하죠.'
    UNION ALL SELECT 2, 14, 8, '저도 첫날 동선을 한 번 더 볼게요. 사진은 둘째 날에 많이 찍고 싶어요.'
    UNION ALL SELECT 2, 15, 3, '투표는 저녁까지 기다릴게요. 날씨 보고 순서만 바꿔도 되고요.'
    UNION ALL SELECT 2, 16, 2, '버스 도착 시간이랑 도보 구간 확인한 뒤에 표 던질게요.'
    UNION ALL SELECT 3,  1, 5, '날짜 이틀 정했어요. 첫날은 돌담길 걷고 점심 먹죠.'
    UNION ALL SELECT 3,  2, 6, '둘째 날은 보문호도 좋을 듯해요. 후보안으로 올렸어요.'
    UNION ALL SELECT 3,  3, 0, '박물관 안은 비 오면 괜찮겠네요. 저는 A안에 표 둘게요.'
    UNION ALL SELECT 3,  4, 1, '유적이 연결돼 있어서 저도 A안이 좋아요. 점심만 너무 늦지 않게요.'
    UNION ALL SELECT 3,  5, 4, 'B안도 좋아서 다음 번 여행에 따로 적어 두려고요.'
    UNION ALL SELECT 3,  6, 5, 'A안으로 확정하고 준비물 적어 둘게요. 합류 장소는 입구 쪽이에요.'
    UNION ALL SELECT 3,  7, NULL, '경주 A안 · 돌담길과 박물관 계획안을 확정했어요.'
    UNION ALL SELECT 3,  8, 6, '도착했어요. 돌담 옆에서 모자 쓴 사람 찾으면 저예요.'
    UNION ALL SELECT 3,  9, 1, '다리 쪽 사진 보내요. 물가에서 찍은 게 더 좋았어요.'
    UNION ALL SELECT 3, 10, 4, '점심 같이 먹은 분들 몫만 넣으면 될 것 같아요.'
    UNION ALL SELECT 3, 11, 5, '버스비도 정산에 추가했어요. 없는 사람 있으면 알려 주세요.'
    UNION ALL SELECT 3, 12, 0, '박물관 근처에서 엽서 골라 줘서 좋았어요. 집에 가며 써 볼게요.'
    UNION ALL SELECT 3, 13, 6, '숙소 결제 내역이랑 인원은 제가 맞춰 봤어요.'
    UNION ALL SELECT 3, 14, 1, '다들 무사히 도착했죠? 오래 걸었는데 발은 괜찮네요.'
    UNION ALL SELECT 3, 15, 4, '사진 정리해 보니 담장 그림자가 제일 좋았어요.'
    UNION ALL SELECT 3, 16, 0, '확정한 일정은 내 계획으로 가져가서 다음 경주 여행 때 다시 볼게요.'
) x ON x.room_no = r.room_no
LEFT JOIN tmp_u3_people u ON u.person_no = x.person_no
LEFT JOIN trip_room_members m ON m.room_id = r.room_id AND m.user_id = u.user_id
WHERE x.person_no IS NULL OR m.user_id IS NOT NULL
ORDER BY r.room_no, x.seq;

INSERT INTO room_wishes (room_id, attraction_no, added_by, memo, created_at)
SELECT r.room_id, s.attraction_no, m.user_id, x.memo, @u3_now - INTERVAL (r.days_ago - 1) DAY
FROM tmp_u3_rooms r
JOIN (
    SELECT 2 AS room_no, 3 AS person_no, 'gangneung_lake' AS route_key, 2 AS stop_seq, '호수는 광장 근처만' AS memo
    UNION ALL SELECT 2, 7, 'gangneung_coast', 2, '음료는 따뜻한 걸로'
    UNION ALL SELECT 2, 8, 'gangneung_old', 1, '비 오지 않으면 마당도 걸어요'
    UNION ALL SELECT 2, 2, 'gangneung_lake', 4, '바다 보고 집에 갈 때 마지막 장소'
    UNION ALL SELECT 2, 0, 'gangneung_old', 4, '기차 시간 맞으면 들러요'
    UNION ALL SELECT 3, 5, 'gyeongju_center', 1, '돌담 사진'
    UNION ALL SELECT 3, 1, 'gyeongju_center', 4, '물가 쪽으로 내려가 보기'
    UNION ALL SELECT 3, 0, 'gyeongju_museum', 1, '전날 본 유적 책 찾아보기'
    UNION ALL SELECT 3, 6, 'gyeongju_bomun', 2, '반 바퀴만 걸어도 좋을 듯'
    UNION ALL SELECT 3, 4, 'gyeongju_museum', 2, '날씨 좋으면 연못가로'
) x ON x.room_no = r.room_no
JOIN tmp_u3_people u ON u.person_no = x.person_no
JOIN trip_room_members m ON m.room_id = r.room_id AND m.user_id = u.user_id
JOIN tmp_u3_stops s ON s.route_key = x.route_key AND s.seq = x.stop_seq AND s.attraction_no IS NOT NULL;

INSERT INTO room_wish_likes (wish_id, user_id)
SELECT w.wish_id, m.user_id
FROM tmp_u3_rooms r
JOIN room_wishes w ON w.room_id = r.room_id
JOIN trip_room_members m ON m.room_id = r.room_id AND m.user_id <> w.added_by
JOIN tmp_u3_people u ON u.user_id = m.user_id
WHERE MOD(w.wish_id + u.person_no, 4) <> 0;

INSERT INTO room_tasks (room_id, title, assignee_id, done, created_by, created_at, updated_at)
SELECT r.room_id, x.title, assignee.user_id, x.done, tr.owner_id,
       @u3_now - INTERVAL (r.days_ago - 1) DAY, @u3_now - INTERVAL 2 DAY
FROM tmp_u3_rooms r
JOIN trip_rooms tr ON tr.room_id = r.room_id
JOIN (
    SELECT 1 AS room_no, 0 AS person_no, '교대 근무자 가능한 날 다시 확인' AS title, 0 AS done
    UNION ALL SELECT 1, 1, '날짜 후보 열어 두기', 1
    UNION ALL SELECT 1, 2, '인천역 만날 위치 찾아보기', 0
    UNION ALL SELECT 2, 0, '숙소 예약금 적기', 1
    UNION ALL SELECT 2, 7, '비 오면 볼 전시 후보 남기기', 0
    UNION ALL SELECT 2, 2, '도착 열차 시간 공유하기', 0
    UNION ALL SELECT 2, 3, '경포 쪽 산책 구간 고르기', 1
    UNION ALL SELECT 3, 6, '숙소 결제 합계 확인', 1
    UNION ALL SELECT 3, 5, '버스비 기록 올리기', 1
    UNION ALL SELECT 3, 1, '사진 골라서 서로 공유하기', 0
    UNION ALL SELECT 3, 4, '점심 함께 먹은 사람 확인', 1
) x ON x.room_no = r.room_no
LEFT JOIN tmp_u3_people u ON u.person_no = x.person_no
LEFT JOIN trip_room_members assignee ON assignee.room_id = r.room_id AND assignee.user_id = u.user_id;

INSERT INTO room_proposals (room_id, plan_id, created_by, source, day_count)
SELECT r.room_id, p.plan_id, x.user_id, 'MANUAL', JSON_LENGTH(p.routes)
FROM tmp_u3_rooms r
JOIN tmp_u3_plans p ON p.room_no = r.room_no
JOIN plans x ON x.plan_id = p.plan_id
JOIN trip_room_members m ON m.room_id = r.room_id AND m.user_id = x.user_id
ORDER BY p.seed_no;

INSERT INTO room_votes (room_id, user_id, proposal_id)
SELECT r.room_id, m.user_id, q.proposal_id
FROM tmp_u3_rooms r
JOIN (
    SELECT 2 AS room_no, 3 AS person_no, 25 AS plan_seed
    UNION ALL SELECT 2, 0, 26
    UNION ALL SELECT 2, 7, 25
    UNION ALL SELECT 2, 8, 25
    UNION ALL SELECT 3, 5, 27
    UNION ALL SELECT 3, 6, 28
    UNION ALL SELECT 3, 0, 27
    UNION ALL SELECT 3, 1, 27
    UNION ALL SELECT 3, 4, 27
) x ON x.room_no = r.room_no
JOIN tmp_u3_people u ON u.person_no = x.person_no
JOIN trip_room_members m ON m.room_id = r.room_id AND m.user_id = u.user_id
JOIN tmp_u3_plans p ON p.seed_no = x.plan_seed
JOIN room_proposals q ON q.room_id = r.room_id AND q.plan_id = p.plan_id;

-- 방과 계획안의 순환 외래키 때문에 이번에 넣은 방만 마지막에 확정한다.
UPDATE trip_rooms t
JOIN tmp_u3_rooms r ON r.room_id = t.room_id AND r.room_no = 3
JOIN tmp_u3_plans p ON p.room_no = r.room_no AND p.seed_no = 27
JOIN room_proposals q ON q.room_id = t.room_id AND q.plan_id = p.plan_id
SET t.status = 'CONFIRMED', t.confirmed_proposal_id = q.proposal_id, t.updated_at = t.activity_at;

INSERT INTO room_expenses (room_id, payer_id, payer_name, title, category, amount, spent_date, memo,
                           created_by, created_at, updated_at)
SELECT r.room_id, m.user_id, u.user_name, x.title, x.category, x.amount,
       @u3_today + INTERVAL x.spent_in DAY, x.memo, m.user_id,
       @u3_now + INTERVAL x.spent_in DAY, @u3_now + INTERVAL x.spent_in DAY
FROM tmp_u3_rooms r
JOIN (
    SELECT 2 AS room_no, 0 AS person_no, '숙소 예약금' AS title, 'LODGING' AS category,
           75000 AS amount, -3 AS spent_in, '시연용 선결제 기록' AS memo
    UNION ALL SELECT 3, 6, '숙소 결제', 'LODGING', 157500, -8, '다섯 명 숙박비'
    UNION ALL SELECT 3, 5, '도심 버스비', 'TRANSPORT', 17500, -8, '한 명이 먼저 결제'
    UNION ALL SELECT 3, 4, '첫날 점심', 'FOOD', 58000, -8, '시연용 식사 비용'
    UNION ALL SELECT 3, 6, '박물관 뒤 체험비', 'ACTIVITY', 23000, -7, '세 명만 참여'
) x ON x.room_no = r.room_no
JOIN tmp_u3_people u ON u.person_no = x.person_no
JOIN trip_room_members m ON m.room_id = r.room_id AND m.user_id = u.user_id;

INSERT INTO room_expense_shares (expense_id, user_id, share_amount)
SELECT e.expense_id, e.user_id,
       e.amount DIV e.people + IF(e.seq <= MOD(e.amount, e.people), 1, 0)
FROM (
    SELECT x.expense_id, x.amount, m.user_id,
           COUNT(*) OVER (PARTITION BY x.expense_id) AS people,
           ROW_NUMBER() OVER (PARTITION BY x.expense_id ORDER BY m.joined_at, m.user_id) AS seq
    FROM tmp_u3_rooms r
    JOIN room_expenses x ON x.room_id = r.room_id
    JOIN trip_room_members m ON m.room_id = r.room_id
    WHERE x.category <> 'ACTIVITY' OR m.user_id IN ('ssafy', 'archhunter', 'windowseat')
) e;

-- 알림의 링크는 해당 화면과 실제로 생성된 행을 가리킨다.
INSERT INTO notifications (user_id, type, title, body, link, actor_id, is_read, created_at)
SELECT q.user_id, 'QNA_ANSWER', '질문에 답변이 달렸어요', q.title,
       CONCAT('/qna/', q.qna_id), a.user_id, 0, a.created_at
FROM tmp_u3_questions t
JOIN qna_questions q ON q.qna_id = t.qna_id AND q.user_id = 'ssafy'
JOIN qna_answers a ON a.qna_id = q.qna_id;

INSERT INTO notifications (user_id, type, title, body, link, actor_id, is_read, created_at)
SELECT b.user_id, 'BOARD_COMMENT', '내 글에 댓글이 달렸어요', LEFT(c.content, 100),
       CONCAT('/boards/', b.board_id), c.user_id, c.comment_id % 2, c.created_at
FROM tmp_u3_posts t
JOIN boards b ON b.board_id = t.board_id AND b.user_id = 'ssafy'
JOIN comments c ON c.board_id = b.board_id AND c.user_id <> b.user_id
ORDER BY c.comment_id;

INSERT INTO notifications (user_id, type, title, body, link, actor_id, is_read, created_at)
SELECT 'ssafy', 'ROOM_NUDGE', '여행방 재촉 알림',
       IF(r.room_no = 1, '월미도에 갈 수 있는 날을 골라 주세요.', '강릉 방의 두 계획안을 확인해 주세요.'),
       CONCAT('/rooms/', r.room_id, IF(r.room_no = 1, '?tab=dates', '?tab=plans')),
       m.owner_id, r.room_no = 2, @u3_now - INTERVAL 2 HOUR
FROM tmp_u3_rooms r
JOIN trip_rooms m ON m.room_id = r.room_id
JOIN trip_room_members u ON u.room_id = r.room_id AND u.user_id = 'ssafy'
WHERE r.room_no IN (1, 2);

INSERT INTO notifications (user_id, type, title, body, link, actor_id, is_read, created_at)
SELECT u.user_id, 'FRIEND_REQUEST', '친구 요청이 왔어요', CONCAT(a.user_name, ' 님이 친구 요청을 보냈어요.'),
       '/friends', a.user_id, 0, f.created_at
FROM members u
JOIN members a ON a.user_id = 'jettywalk'
JOIN friendships f ON f.user_lo = LEAST(u.user_id, a.user_id) AND f.user_hi = GREATEST(u.user_id, a.user_id)
    AND f.requester_id = a.user_id AND f.status = 'PENDING'
LEFT JOIN notifications n ON n.user_id = u.user_id AND n.type = 'FRIEND_REQUEST'
    AND n.actor_id = a.user_id AND n.link = '/friends'
WHERE u.user_id = 'ssafy' AND n.notification_id IS NULL;

COMMIT;
DO RELEASE_LOCK('ssafy_trip.37_sample_more');

-- 적용 후 테이블별 전체 개수와 이번 시드의 최근 지역 로그를 보여 준다.
SELECT 'members' AS table_name, COUNT(*) AS row_count FROM members
UNION ALL SELECT 'plans', COUNT(*) FROM plans
UNION ALL SELECT 'public_plans', COUNT(*) FROM plans WHERE is_public = 1
UNION ALL SELECT 'featured_plans', COUNT(*) FROM plans WHERE is_public = 1 AND featured = 1
UNION ALL SELECT 'plan_regions', COUNT(*) FROM plan_regions
UNION ALL SELECT 'plan_items', COUNT(*) FROM plan_items
UNION ALL SELECT 'plan_likes', COUNT(*) FROM plan_likes
UNION ALL SELECT 'plan_checklists', COUNT(*) FROM plan_checklists
UNION ALL SELECT 'bookmark_folders', COUNT(*) FROM bookmark_folders
UNION ALL SELECT 'bookmarks', COUNT(*) FROM bookmarks
UNION ALL SELECT 'hotplaces', COUNT(*) FROM hotplaces
UNION ALL SELECT 'hotplace_likes', COUNT(*) FROM hotplace_likes
UNION ALL SELECT 'boards', COUNT(*) FROM boards
UNION ALL SELECT 'board_places', COUNT(*) FROM board_places
UNION ALL SELECT 'comments', COUNT(*) FROM comments
UNION ALL SELECT 'qna_questions', COUNT(*) FROM qna_questions
UNION ALL SELECT 'qna_answers', COUNT(*) FROM qna_answers
UNION ALL SELECT 'notices', COUNT(*) FROM notices
UNION ALL SELECT 'friendships', COUNT(*) FROM friendships
UNION ALL SELECT 'user_tastes', COUNT(*) FROM user_tastes
UNION ALL SELECT 'region_interest_logs', COUNT(*) FROM region_interest_logs
UNION ALL SELECT 'u3_region_interest_last_30_days', COUNT(*)
    FROM tmp_u3_interest x
    WHERE x.created_at BETWEEN @u3_now - INTERVAL 30 DAY AND @u3_now
      AND EXISTS (
          SELECT 1 FROM region_interest_logs l
          WHERE l.created_at = x.created_at AND l.sido_code = x.sido_code
            AND l.source = x.source AND l.gugun_code IS NULL
      )
UNION ALL SELECT 'notifications', COUNT(*) FROM notifications
UNION ALL SELECT 'trip_rooms', COUNT(*) FROM trip_rooms
UNION ALL SELECT 'trip_room_members', COUNT(*) FROM trip_room_members
UNION ALL SELECT 'room_available_dates', COUNT(*) FROM room_available_dates
UNION ALL SELECT 'room_messages', COUNT(*) FROM room_messages
UNION ALL SELECT 'room_wishes', COUNT(*) FROM room_wishes
UNION ALL SELECT 'room_wish_likes', COUNT(*) FROM room_wish_likes
UNION ALL SELECT 'room_tasks', COUNT(*) FROM room_tasks
UNION ALL SELECT 'room_proposals', COUNT(*) FROM room_proposals
UNION ALL SELECT 'room_votes', COUNT(*) FROM room_votes
UNION ALL SELECT 'room_expenses', COUNT(*) FROM room_expenses
UNION ALL SELECT 'room_expense_shares', COUNT(*) FROM room_expense_shares;

SELECT DISTINCT area_code, title
FROM tmp_u3_stops
WHERE attraction_no IS NULL
ORDER BY area_code, title;

DROP TEMPORARY TABLE IF EXISTS tmp_u3_lock, tmp_u3_people, tmp_u3_stops, tmp_u3_plans,
    tmp_u3_plan_days, tmp_u3_rooms, tmp_u3_reactions, tmp_u3_hotplaces, tmp_u3_posts, tmp_u3_questions,
    tmp_u3_interest;
