-- =====================================================================
-- 09_ai_chat.sql : AI 여행 도우미 2.0 — 대화·메시지·일정 초안 저장
-- 실행 : mysql -ussafy -p --default-character-set=utf8mb4 ssafy_trip < 09_ai_chat.sql
-- 00 ~ 08 다음에 실행한다. CREATE TABLE IF NOT EXISTS 라 다시 실행해도 안전하다.
-- 로그인 회원의 대화만 저장한다 (비로그인은 세션 메모리). 회원을 지우면 대화도 함께 지워진다.
-- =====================================================================
SET NAMES utf8mb4;
USE ssafy_trip;

CREATE TABLE IF NOT EXISTS ai_conversations (
  conversation_id CHAR(36)     NOT NULL PRIMARY KEY COMMENT 'UUID',
  user_id         VARCHAR(20)  NOT NULL COMMENT '대화 주인 (members.user_id)',
  title           VARCHAR(100) DEFAULT NULL COMMENT '첫 사용자 메시지 앞 30자',
  created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX ai_conversations_user_idx (user_id, updated_at),
  CONSTRAINT ai_conversations_member_fk FOREIGN KEY (user_id) REFERENCES members(user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT 'AI 대화';

CREATE TABLE IF NOT EXISTS ai_messages (
  message_id      BIGINT       AUTO_INCREMENT PRIMARY KEY,
  conversation_id CHAR(36)     NOT NULL,
  role            ENUM('USER','ASSISTANT') NOT NULL,
  content         TEXT         NOT NULL,
  draft_id        CHAR(36)     DEFAULT NULL COMMENT '이 답변과 함께 만든 일정 초안',
  created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX ai_messages_conv_idx (conversation_id, message_id),
  CONSTRAINT ai_messages_conv_fk FOREIGN KEY (conversation_id) REFERENCES ai_conversations(conversation_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT 'AI 대화 메시지 (사용자·도우미 글만)';

CREATE TABLE IF NOT EXISTS ai_itinerary_drafts (
  draft_id        CHAR(36)     NOT NULL PRIMARY KEY COMMENT 'UUID',
  conversation_id CHAR(36)     NOT NULL,
  body            JSON         NOT NULL COMMENT '일정 초안 본문',
  created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX ai_drafts_conv_idx (conversation_id),
  CONSTRAINT ai_drafts_conv_fk FOREIGN KEY (conversation_id) REFERENCES ai_conversations(conversation_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT 'AI 일정 초안';
