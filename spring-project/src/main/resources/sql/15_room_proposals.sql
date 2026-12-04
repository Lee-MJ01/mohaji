-- 여행방 계획안, 투표, 확정된 계획의 개인 복사 기록
USE ssafy_trip;

CREATE TABLE room_proposals (
  proposal_id INT AUTO_INCREMENT PRIMARY KEY,
  room_id CHAR(36) NOT NULL,
  plan_id INT NOT NULL UNIQUE,
  created_by VARCHAR(20),
  source ENUM('MANUAL','AI','COPY') NOT NULL,
  day_count TINYINT NOT NULL CHECK (day_count BETWEEN 1 AND 10),
  version BIGINT NOT NULL DEFAULT 0,
  UNIQUE KEY proposal_room (room_id, proposal_id),
  FOREIGN KEY (room_id) REFERENCES trip_rooms(room_id) ON DELETE CASCADE,
  FOREIGN KEY (plan_id) REFERENCES plans(plan_id) ON DELETE CASCADE,
  FOREIGN KEY (created_by) REFERENCES members(user_id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE room_votes (
  room_id CHAR(36) NOT NULL,
  user_id VARCHAR(20) NOT NULL,
  proposal_id INT NOT NULL,
  PRIMARY KEY (room_id, user_id),
  FOREIGN KEY (room_id, user_id) REFERENCES trip_room_members(room_id, user_id) ON DELETE CASCADE,
  FOREIGN KEY (room_id, proposal_id) REFERENCES room_proposals(room_id, proposal_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE room_takeaways (
  room_id CHAR(36) NOT NULL,
  user_id VARCHAR(20) NOT NULL,
  plan_id INT NOT NULL UNIQUE,
  PRIMARY KEY (room_id, user_id),
  FOREIGN KEY (room_id) REFERENCES trip_rooms(room_id) ON DELETE CASCADE,
  FOREIGN KEY (user_id) REFERENCES members(user_id) ON DELETE CASCADE,
  FOREIGN KEY (plan_id) REFERENCES plans(plan_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE room_proposal_ops (
  proposal_id INT NOT NULL,
  op_id CHAR(36) NOT NULL,
  version BIGINT NOT NULL,
  actor_id VARCHAR(20) NOT NULL,
  result JSON NOT NULL,
  PRIMARY KEY (proposal_id, op_id),
  UNIQUE KEY proposal_version (proposal_id, version),
  FOREIGN KEY (proposal_id) REFERENCES room_proposals(proposal_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

ALTER TABLE trip_rooms ADD CONSTRAINT room_confirmed_proposal_fk
  FOREIGN KEY (confirmed_proposal_id) REFERENCES room_proposals(proposal_id) ON DELETE SET NULL;
