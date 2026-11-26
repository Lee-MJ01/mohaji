-- =====================================================================
-- 06_qna.sql : QnA 게시판 (F115) 테이블 + 시연용 샘플
-- 실행 : mysql -ussafy -pssafy --default-character-set=utf8mb4 ssafy_trip < 06_qna.sql
-- =====================================================================
SET NAMES utf8mb4;
USE ssafy_trip;

CREATE TABLE IF NOT EXISTS qna_questions (
  qna_id     INT AUTO_INCREMENT PRIMARY KEY,
  user_id    VARCHAR(20)   NOT NULL,
  title      VARCHAR(100)  NOT NULL,
  content    TEXT          NOT NULL,
  is_secret  TINYINT(1)    NOT NULL DEFAULT 0,
  hit        INT           NOT NULL DEFAULT 0,
  created_at DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME      NULL ON UPDATE CURRENT_TIMESTAMP,
  INDEX qna_created_idx (created_at),
  CONSTRAINT qna_member_fk FOREIGN KEY (user_id) REFERENCES members(user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT 'QnA 질문';

CREATE TABLE IF NOT EXISTS qna_answers (
  answer_id  INT AUTO_INCREMENT PRIMARY KEY,
  qna_id     INT           NOT NULL,
  user_id    VARCHAR(20)   NOT NULL,
  content    TEXT          NOT NULL,
  created_at DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME      NULL ON UPDATE CURRENT_TIMESTAMP,
  INDEX qna_answers_qna_idx (qna_id),
  CONSTRAINT qna_answers_qna_fk    FOREIGN KEY (qna_id)  REFERENCES qna_questions(qna_id) ON DELETE CASCADE,
  CONSTRAINT qna_answers_member_fk FOREIGN KEY (user_id) REFERENCES members(user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT 'QnA 답변 (관리자)';

-- 시연용 샘플 3건 : 답변 완료 1, 대기 1, 비밀 1 (처음 한 번만 실행)
INSERT INTO qna_questions (user_id, title, content, is_secret, hit) VALUES
('traveler1', '여행 계획을 다른 사람과 공유할 수 있나요?', '만든 여행 계획을 친구에게 보여 주고 싶어요. 방법이 있을까요?', 0, 5),
('seaview',   '부산 관광지 사진이 안 보여요', '해운대 상세 화면에서 사진 갤러리가 비어 있어요.', 0, 2),
('traveler1', '계정 관련 문의드려요', '비밀번호 변경 후 로그인이 잘 안 돼요. 확인 부탁드려요.', 1, 1);

INSERT INTO qna_answers (qna_id, user_id, content)
SELECT q.qna_id, 'admin', '여행 계획 화면에서 "공개"로 바꾸면 주소로 다른 사람도 볼 수 있어요.'
FROM qna_questions q WHERE q.title = '여행 계획을 다른 사람과 공유할 수 있나요?' LIMIT 1;
