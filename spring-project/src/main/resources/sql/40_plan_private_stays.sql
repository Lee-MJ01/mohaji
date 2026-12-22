-- 39_privacy.sql 적용 뒤 한 번 실행한다.
SET NAMES utf8mb4;
USE ssafy_trip;

-- 공개 계획을 복사할 때 좌표가 가려진 숙소를 일정에 남길 수 있다.
ALTER TABLE plan_items
  DROP CHECK plan_items_place_ck,
  ADD CONSTRAINT plan_items_place_privacy_ck CHECK (
    (attraction_no IS NOT NULL AND place_name IS NULL) OR
    (attraction_no IS NULL AND place_name IS NOT NULL AND place_sido IS NOT NULL AND (
      (place_lat IS NOT NULL AND place_lng IS NOT NULL) OR
      (place_kind IS NOT NULL AND place_kind = 'HOTEL' AND place_name = '숙소'
       AND place_lat IS NULL AND place_lng IS NULL AND place_addr IS NULL AND kakao_id IS NULL)
    )));
