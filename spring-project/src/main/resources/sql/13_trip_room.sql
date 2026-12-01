-- =====================================================================
-- 13_trip_room.sql : 여행방 1부 — 방·멤버·대화·날짜·찜·할 일
-- 실행 : mysql -ussafy -p --default-character-set=utf8mb4 --init-command="SET SESSION restrict_fk_on_non_standard_key=OFF" ssafy_trip < 13_trip_room.sql
-- 12 다음에 한 번만 실행한다. CREATE TABLE IF NOT EXISTS 라 다시 실행해도 안전하다.
-- 방장(owner_id)은 RESTRICT : 방장 탈퇴는 서비스가 방장 넘기기·방 삭제를 먼저 하도록 강제한다.
-- 그 밖의 회원 참조는 CASCADE(멤버·가능한 날·좋아요) 또는 SET NULL(대화·찜·할 일 흔적은 남김).
-- =====================================================================
SET NAMES utf8mb4;
USE ssafy_trip;

CREATE TABLE IF NOT EXISTS trip_rooms (
  room_id               CHAR(36)    NOT NULL PRIMARY KEY COMMENT 'UUID',
  owner_id              VARCHAR(20) NOT NULL COMMENT '방장 (members.user_id)',
  title                 VARCHAR(40) NOT NULL COMMENT '방 이름',
  invite_token          VARCHAR(64) NOT NULL COMMENT '초대 링크 토큰 (로그·문서에 남기지 않는다)',
  status                ENUM('PLANNING','CONFIRMED') NOT NULL DEFAULT 'PLANNING' COMMENT '계획 중 / 확정',
  date_window_start     DATE        DEFAULT NULL COMMENT '날짜 후보 기간 시작',
  date_window_end       DATE        DEFAULT NULL COMMENT '날짜 후보 기간 끝',
  trip_start            DATE        DEFAULT NULL COMMENT '정한 여행 시작일',
  trip_end              DATE        DEFAULT NULL COMMENT '정한 여행 종료일',
  budget_per_person     INT         DEFAULT NULL COMMENT '1인 예산(원), NULL=미정',
  confirmed_proposal_id INT         DEFAULT NULL COMMENT '확정된 계획안 (8단계에서 FK 추가)',
  created_at            DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at            DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  activity_at           DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '대화·변경이 있었던 마지막 시각 (새 소식 표시용)',
  UNIQUE KEY trip_rooms_token_uk (invite_token),
  INDEX trip_rooms_owner_idx (owner_id),
  CONSTRAINT trip_rooms_owner_fk FOREIGN KEY (owner_id) REFERENCES members(user_id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT '여행방';

CREATE TABLE IF NOT EXISTS trip_room_members (
  room_id      CHAR(36)    NOT NULL,
  user_id      VARCHAR(20) NOT NULL,
  role         ENUM('OWNER','EDITOR') NOT NULL DEFAULT 'EDITOR' COMMENT '방장 / 편집자',
  joined_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '들어온 시각 (밀리초, 먼저 들어온 사람 판정)',
  last_seen_at DATETIME(3) DEFAULT NULL COMMENT '방을 마지막으로 본 시각 (새 소식 표시용)',
  PRIMARY KEY (room_id, user_id),
  INDEX trip_room_members_user_idx (user_id),
  CONSTRAINT trip_room_members_room_fk FOREIGN KEY (room_id) REFERENCES trip_rooms(room_id) ON DELETE CASCADE,
  CONSTRAINT trip_room_members_user_fk FOREIGN KEY (user_id) REFERENCES members(user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT '여행방 멤버';

CREATE TABLE IF NOT EXISTS room_messages (
  message_id BIGINT       AUTO_INCREMENT PRIMARY KEY,
  room_id    CHAR(36)     NOT NULL,
  user_id    VARCHAR(20)  DEFAULT NULL COMMENT '보낸 사람, 시스템 메시지·탈퇴한 회원이면 NULL',
  kind       ENUM('USER','SYSTEM') NOT NULL DEFAULT 'USER',
  content    VARCHAR(500) NOT NULL,
  created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX room_messages_room_idx (room_id, message_id),
  CONSTRAINT room_messages_room_fk FOREIGN KEY (room_id) REFERENCES trip_rooms(room_id) ON DELETE CASCADE,
  CONSTRAINT room_messages_user_fk FOREIGN KEY (user_id) REFERENCES members(user_id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT '여행방 대화';

CREATE TABLE IF NOT EXISTS room_available_dates (
  room_id CHAR(36)    NOT NULL,
  user_id VARCHAR(20) NOT NULL,
  day     DATE        NOT NULL COMMENT '갈 수 있는 날',
  PRIMARY KEY (room_id, user_id, day),
  CONSTRAINT room_available_dates_room_fk FOREIGN KEY (room_id) REFERENCES trip_rooms(room_id) ON DELETE CASCADE,
  CONSTRAINT room_available_dates_user_fk FOREIGN KEY (user_id) REFERENCES members(user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT '멤버별 가능한 날';

CREATE TABLE IF NOT EXISTS room_wishes (
  wish_id       INT          AUTO_INCREMENT PRIMARY KEY,
  room_id       CHAR(36)     NOT NULL,
  attraction_no INT          NOT NULL COMMENT '찜한 관광지 (attractions.no)',
  added_by      VARCHAR(20)  DEFAULT NULL COMMENT '찜한 사람, 탈퇴하면 NULL',
  memo          VARCHAR(100) DEFAULT NULL,
  created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY room_wishes_place_uk (room_id, attraction_no),
  CONSTRAINT room_wishes_room_fk FOREIGN KEY (room_id) REFERENCES trip_rooms(room_id) ON DELETE CASCADE,
  CONSTRAINT room_wishes_attraction_fk FOREIGN KEY (attraction_no) REFERENCES attractions(no) ON DELETE CASCADE,
  CONSTRAINT room_wishes_user_fk FOREIGN KEY (added_by) REFERENCES members(user_id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT '여행방 찜';

CREATE TABLE IF NOT EXISTS room_wish_likes (
  wish_id INT         NOT NULL,
  user_id VARCHAR(20) NOT NULL,
  PRIMARY KEY (wish_id, user_id),
  CONSTRAINT room_wish_likes_wish_fk FOREIGN KEY (wish_id) REFERENCES room_wishes(wish_id) ON DELETE CASCADE,
  CONSTRAINT room_wish_likes_user_fk FOREIGN KEY (user_id) REFERENCES members(user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT '찜 좋아요';

CREATE TABLE IF NOT EXISTS room_tasks (
  task_id     INT         AUTO_INCREMENT PRIMARY KEY,
  room_id     CHAR(36)    NOT NULL,
  title       VARCHAR(60) NOT NULL,
  assignee_id VARCHAR(20) DEFAULT NULL COMMENT '담당자, 나가거나 탈퇴하면 NULL',
  done        TINYINT(1)  NOT NULL DEFAULT 0,
  created_by  VARCHAR(20) DEFAULT NULL COMMENT '만든 사람, 탈퇴하면 NULL',
  created_at  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX room_tasks_room_idx (room_id),
  CONSTRAINT room_tasks_room_fk FOREIGN KEY (room_id) REFERENCES trip_rooms(room_id) ON DELETE CASCADE,
  CONSTRAINT room_tasks_assignee_fk FOREIGN KEY (assignee_id) REFERENCES members(user_id) ON DELETE SET NULL,
  CONSTRAINT room_tasks_creator_fk FOREIGN KEY (created_by) REFERENCES members(user_id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT '여행방 할 일';
