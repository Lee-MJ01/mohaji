-- =====================================================
-- EnjoyTrip 추가 스키마 (Spring PJT)
-- 실행 순서: 01_schema.sql -> 02_dump.sql -> 03_enjoytrip.sql
-- =====================================================
SET NAMES utf8mb4;
USE `ssafy_trip`;

-- -----------------------------------------------------
-- 1) 제공 데이터 보정
--    contenttypes 39 번 이름이 '관광지'로 잘못 들어 있어 '음식점'으로 바로잡는다.
-- -----------------------------------------------------
UPDATE `contenttypes` SET `content_type_name` = '음식점' WHERE `content_type_id` = 39;

-- -----------------------------------------------------
-- 2) 회원 테이블 (F107 회원 관리, F108 로그인 관리)
-- -----------------------------------------------------
DROP TABLE IF EXISTS `members`;

CREATE TABLE `members` (
  `user_id`      VARCHAR(20)  NOT NULL                           COMMENT '아이디',
  `user_name`    VARCHAR(30)  NOT NULL                           COMMENT '이름',
  `user_pw`      CHAR(64)     NOT NULL                           COMMENT '비밀번호 (SHA-256 hex)',
  `email_id`     VARCHAR(50)  NOT NULL                           COMMENT '이메일 아이디',
  `email_domain` VARCHAR(50)  NOT NULL                           COMMENT '이메일 도메인',
  `sido_code`    INT          DEFAULT NULL                       COMMENT '관심 지역 시도코드',
  `gugun_code`   INT          DEFAULT NULL                       COMMENT '관심 지역 구군코드 (sido_code 와 함께 사용)',
  `join_date`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '가입일',
  PRIMARY KEY (`user_id`),
  UNIQUE INDEX `members_email_UNIQUE` (`email_id`, `email_domain`),
  INDEX `members_sido_fk_idx` (`sido_code`),
  CONSTRAINT `members_sido_fk`
    FOREIGN KEY (`sido_code`) REFERENCES `sidos` (`sido_code`)
    ON DELETE SET NULL
)
ENGINE = InnoDB
DEFAULT CHARACTER SET = utf8mb4
COLLATE = utf8mb4_0900_ai_ci
COMMENT '회원정보테이블';

-- -----------------------------------------------------
-- 3) 조회 성능용 인덱스 (지역 + 유형 조건 검색)
-- -----------------------------------------------------
CREATE INDEX `attractions_area_type_idx` ON `attractions` (`area_code`, `si_gun_gu_code`, `content_type_id`);

-- -----------------------------------------------------
-- 4) 테스트 계정 : ssafy / ssafy
-- -----------------------------------------------------
INSERT INTO `members` (`user_id`, `user_name`, `user_pw`, `email_id`, `email_domain`, `sido_code`, `gugun_code`)
VALUES ('ssafy', '김싸피', SHA2('ssafy', 256), 'ssafy', 'ssafy.com', 1, 1);
