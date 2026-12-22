-- 38_plan_cost_extras.sql 적용 뒤 한 번 실행한다.
SET NAMES utf8mb4;
USE ssafy_trip;

-- 여행방에서 시작한 AI 대화는 이후 요청에도 같은 방의 멤버 권한을 확인한다.
-- 방이 삭제되더라도 방 연결은 남겨 이후 스트림이 공개 대화로 처리되지 않게 한다.
ALTER TABLE ai_conversations
  ADD COLUMN room_id CHAR(36) DEFAULT NULL COMMENT '여행방에서 시작한 대화의 방 ID';
