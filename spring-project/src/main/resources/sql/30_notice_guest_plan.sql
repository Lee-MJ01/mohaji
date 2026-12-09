-- U15 공지 1번("서비스 이용 안내") 문구 갱신: 비로그인 여행 계획 작성 기능 반영
-- 23_room_manager.sql 이후 아무 때나 실행해도 된다 (24_route_cache.sql 과 번호가 겹치지 않게 30번). 조건부 UPDATE 라 여러 번 실행해도 안전하다.

UPDATE notices
SET content = 'EnjoyTrip 에 오신 것을 환영해요!\n\n- 관광지는 지역·테마·이름으로 검색할 수 있어요.\n- 여행 계획은 로그인 없이도 바로 만들어 볼 수 있고, 로그인하면 저장·공유와 여행방 공동 편집까지 이용할 수 있어요.\n- 핫플레이스에는 다녀온 곳의 사진을 올려 주세요.'
WHERE notice_id = 1
  AND title = '서비스 이용 안내'
  AND content LIKE '%여행 계획은 로그인 후 만들고%';
