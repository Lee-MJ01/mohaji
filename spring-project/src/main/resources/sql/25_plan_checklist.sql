-- F6: 개인 여행 계획 준비물 체크리스트 테이블 (25번)
-- 다시 실행해도 안전하도록 IF NOT EXISTS 를 사용한다.
CREATE TABLE IF NOT EXISTS plan_checklists (
    item_id     INT          NOT NULL AUTO_INCREMENT,
    plan_id     INT          NOT NULL,
    title       VARCHAR(60)  NOT NULL,
    category    VARCHAR(20)  NULL,
    checked     TINYINT(1)   NOT NULL DEFAULT 0,
    seq         INT          NOT NULL DEFAULT 0,
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (item_id),
    INDEX idx_plan_checklists_plan (plan_id, seq, item_id),
    CONSTRAINT fk_plan_checklists_plan FOREIGN KEY (plan_id) REFERENCES plans (plan_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
