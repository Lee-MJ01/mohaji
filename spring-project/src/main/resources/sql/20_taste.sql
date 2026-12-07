-- =====================================================================
-- 20_taste.sql : 여행 취향 (밸런스 게임 결과)
-- 실행 : mysql -ussafy -pssafy --default-character-set=utf8mb4 ssafy_trip < 20_taste.sql
-- 19 다음에 한 번만 실행한다. CREATE TABLE IF NOT EXISTS 라 다시 실행해도 안전하다.
-- answers : 질문 순서대로 한 글자씩 A·B·-(상관없음). 질문 목록은 서버 TasteQuestions (question_set 이 버전)
-- 축 점수 : -100 ~ 100 (음수 = 왼쪽, 양수 = 오른쪽). 답에서 서버가 계산해 같이 저장한다 (추천·합의 계산용)
--   pace 여유↔빡빡 · active 힐링↔액티브 · nature 도시↔자연 · food 구경↔먹방 · culture 트렌드↔역사·문화 · budget 가성비↔플렉스
-- =====================================================================
SET NAMES utf8mb4;
USE ssafy_trip;

CREATE TABLE IF NOT EXISTS user_tastes (
  user_id      VARCHAR(20) NOT NULL PRIMARY KEY COMMENT 'members.user_id',
  question_set TINYINT     NOT NULL DEFAULT 1 COMMENT '질문 목록 버전',
  answers      VARCHAR(40) NOT NULL COMMENT '질문 순서대로 A·B·-',
  pace         TINYINT     NOT NULL DEFAULT 0 COMMENT '여유(-) ↔ 빡빡(+)',
  active       TINYINT     NOT NULL DEFAULT 0 COMMENT '힐링(-) ↔ 액티브(+)',
  nature       TINYINT     NOT NULL DEFAULT 0 COMMENT '도시(-) ↔ 자연(+)',
  food         TINYINT     NOT NULL DEFAULT 0 COMMENT '구경(-) ↔ 먹방(+)',
  culture      TINYINT     NOT NULL DEFAULT 0 COMMENT '트렌드(-) ↔ 역사·문화(+)',
  budget       TINYINT     NOT NULL DEFAULT 0 COMMENT '가성비(-) ↔ 플렉스(+)',
  updated_at   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  CONSTRAINT user_tastes_user_fk FOREIGN KEY (user_id) REFERENCES members(user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT '여행 취향 (밸런스 게임)';
