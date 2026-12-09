-- =====================================================================
-- 26_room_expenses.sql : F2 여행방 지출 기록 및 N분의 1 정산
-- 실행 : mysql -ussafy -p --default-character-set=utf8mb4 ssafy_trip < 26_room_expenses.sql
-- CREATE TABLE IF NOT EXISTS 로 다시 실행해도 안전하다.
-- =====================================================================
SET NAMES utf8mb4;
USE ssafy_trip;

CREATE TABLE IF NOT EXISTS room_expenses (
  expense_id  INT          AUTO_INCREMENT PRIMARY KEY,
  room_id     CHAR(36)     NOT NULL COMMENT '여행방 ID',
  payer_id    VARCHAR(20)  NULL COMMENT '결제한 사람 (탈퇴 시 NULL)',
  payer_name  VARCHAR(30)  NULL COMMENT '결제한 사람 이름 스냅샷',
  title       VARCHAR(80)  NOT NULL COMMENT '지출 항목 이름',
  category    VARCHAR(20)  NOT NULL DEFAULT 'ETC' COMMENT 'LODGING, FOOD, TRANSPORT, ACTIVITY, ETC',
  amount      INT          NOT NULL COMMENT '지출 금액(원)',
  spent_date  DATE         NULL COMMENT '지출 날짜',
  memo        VARCHAR(150) NULL COMMENT '메모',
  created_by  VARCHAR(20)  NULL COMMENT '기록한 사람 (탈퇴 시 NULL)',
  created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_room_expenses_room (room_id, spent_date, expense_id),
  CONSTRAINT fk_room_expenses_room FOREIGN KEY (room_id) REFERENCES trip_rooms(room_id) ON DELETE CASCADE,
  CONSTRAINT fk_room_expenses_payer FOREIGN KEY (payer_id) REFERENCES members(user_id) ON DELETE SET NULL,
  CONSTRAINT fk_room_expenses_creator FOREIGN KEY (created_by) REFERENCES members(user_id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT '여행방 지출 기록';

CREATE TABLE IF NOT EXISTS room_expense_shares (
  expense_id   INT         NOT NULL,
  user_id      VARCHAR(20) NOT NULL COMMENT '정산 대상 멤버',
  share_amount INT         NOT NULL COMMENT '해당 멤버의 몫(원)',
  PRIMARY KEY (expense_id, user_id),
  INDEX idx_room_expense_shares_user (user_id),
  CONSTRAINT fk_room_expense_shares_exp FOREIGN KEY (expense_id) REFERENCES room_expenses(expense_id) ON DELETE CASCADE,
  CONSTRAINT fk_room_expense_shares_user FOREIGN KEY (user_id) REFERENCES members(user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT '여행방 지출 멤버별 몫';
