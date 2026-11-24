-- =====================================================================
-- 04_features.sql : EnjoyTrip 전체 기능용 테이블 (게시판·공지·여행 계획·핫플레이스·뉴스) + 관리자 역할
-- 실행 : mysql -ussafy -pssafy --default-character-set=utf8mb4 ssafy_trip < 04_features.sql
-- 이미 적용된 DB 에서 다시 실행하면 오류가 나므로 처음 한 번만 실행한다.
-- =====================================================================
SET NAMES utf8mb4;
USE ssafy_trip;

-- 0) 역할 + 관리자 계정 (admin / admin1234)
ALTER TABLE members ADD COLUMN role VARCHAR(10) NOT NULL DEFAULT 'USER' COMMENT 'USER | ADMIN' AFTER gugun_code;
INSERT INTO members (user_id, user_name, user_pw, email_id, email_domain, role)
VALUES ('admin', '관리자', SHA2('admin1234', 256), 'admin', 'ssafy.com', 'ADMIN');

-- 1) 공유게시판 (F110)
CREATE TABLE boards (
  board_id   INT AUTO_INCREMENT PRIMARY KEY,
  user_id    VARCHAR(20)  NOT NULL,
  title      VARCHAR(100) NOT NULL,
  content    TEXT         NOT NULL,
  hit        INT          NOT NULL DEFAULT 0,
  created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME     NULL ON UPDATE CURRENT_TIMESTAMP,
  INDEX boards_created_idx (created_at),
  CONSTRAINT boards_member_fk FOREIGN KEY (user_id) REFERENCES members(user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT '공유게시판';

CREATE TABLE comments (
  comment_id INT AUTO_INCREMENT PRIMARY KEY,
  board_id   INT          NOT NULL,
  user_id    VARCHAR(20)  NOT NULL,
  content    VARCHAR(500) NOT NULL,
  created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX comments_board_idx (board_id),
  CONSTRAINT comments_board_fk  FOREIGN KEY (board_id) REFERENCES boards(board_id)  ON DELETE CASCADE,
  CONSTRAINT comments_member_fk FOREIGN KEY (user_id)  REFERENCES members(user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT '게시판 댓글';

-- 2) 공지사항 (F109)
CREATE TABLE notices (
  notice_id  INT AUTO_INCREMENT PRIMARY KEY,
  user_id    VARCHAR(20)  NOT NULL,
  title      VARCHAR(100) NOT NULL,
  content    TEXT         NOT NULL,
  pinned     TINYINT(1)   NOT NULL DEFAULT 0,
  hit        INT          NOT NULL DEFAULT 0,
  created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME     NULL ON UPDATE CURRENT_TIMESTAMP,
  INDEX notices_list_idx (pinned, created_at),
  CONSTRAINT notices_member_fk FOREIGN KEY (user_id) REFERENCES members(user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT '공지사항';

-- 3) 여행 계획 (F104)
CREATE TABLE plans (
  plan_id    INT AUTO_INCREMENT PRIMARY KEY,
  user_id    VARCHAR(20)   NOT NULL,
  title      VARCHAR(100)  NOT NULL,
  start_date DATE          NOT NULL,
  end_date   DATE          NOT NULL,
  budget     INT           NULL,
  memo       VARCHAR(1000) NULL,
  is_public  TINYINT(1)    NOT NULL DEFAULT 0,
  created_at DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME      NULL ON UPDATE CURRENT_TIMESTAMP,
  INDEX plans_user_idx (user_id, start_date),
  INDEX plans_public_idx (is_public, created_at),
  CONSTRAINT plans_member_fk FOREIGN KEY (user_id) REFERENCES members(user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT '여행 계획';

CREATE TABLE plan_items (
  item_id       INT AUTO_INCREMENT PRIMARY KEY,
  plan_id       INT  NOT NULL,
  day_no        INT  NOT NULL,
  seq           INT  NOT NULL,
  attraction_no INT  NOT NULL,
  visit_time    TIME NULL,
  cost          INT  NULL,
  memo          VARCHAR(300) NULL,
  UNIQUE INDEX plan_items_order_uq (plan_id, day_no, seq),
  CONSTRAINT plan_items_plan_fk FOREIGN KEY (plan_id) REFERENCES plans(plan_id) ON DELETE CASCADE,
  CONSTRAINT plan_items_attr_fk FOREIGN KEY (attraction_no) REFERENCES attractions(no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT '여행 계획 장소';

-- 4) 핫플레이스 (F105)
CREATE TABLE hotplaces (
  hotplace_id     INT AUTO_INCREMENT PRIMARY KEY,
  user_id         VARCHAR(20)    NOT NULL,
  title           VARCHAR(100)   NOT NULL,
  content_type_id INT            NOT NULL,
  visit_date      DATE           NOT NULL,
  description     VARCHAR(2000)  NULL,
  image_path      VARCHAR(255)   NOT NULL,
  original_name   VARCHAR(255)   NULL,
  latitude        DECIMAL(20,17) NOT NULL,
  longitude       DECIMAL(20,17) NOT NULL,
  address         VARCHAR(200)   NULL,
  sido_code       INT            NULL,
  like_count      INT            NOT NULL DEFAULT 0,
  created_at      DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX hotplaces_filter_idx (sido_code, content_type_id, created_at),
  INDEX hotplaces_geo_idx (latitude, longitude),
  CONSTRAINT hotplaces_member_fk FOREIGN KEY (user_id) REFERENCES members(user_id) ON DELETE CASCADE,
  CONSTRAINT hotplaces_type_fk   FOREIGN KEY (content_type_id) REFERENCES contenttypes(content_type_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT '회원 핫플레이스';

CREATE TABLE hotplace_likes (
  hotplace_id INT         NOT NULL,
  user_id     VARCHAR(20) NOT NULL,
  created_at  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (hotplace_id, user_id),
  CONSTRAINT likes_hotplace_fk FOREIGN KEY (hotplace_id) REFERENCES hotplaces(hotplace_id) ON DELETE CASCADE,
  CONSTRAINT likes_member_fk   FOREIGN KEY (user_id) REFERENCES members(user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT '핫플레이스 좋아요';

-- 5) 뉴스 (F106)
CREATE TABLE news (
  news_id      INT AUTO_INCREMENT PRIMARY KEY,
  title        VARCHAR(300)  NOT NULL,
  link         VARCHAR(700)  NOT NULL,
  link_hash    CHAR(64)      NOT NULL COMMENT 'SHA2(link) - 긴 URL UNIQUE 용',
  source       VARCHAR(100)  NULL,
  summary      VARCHAR(1000) NULL,
  thumbnail    VARCHAR(700)  NULL,
  keyword      VARCHAR(50)   NOT NULL,
  sido_code    INT           NULL,
  published_at DATETIME      NULL,
  crawled_at   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE INDEX news_link_uq (link_hash),
  INDEX news_list_idx (sido_code, published_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT '관광 뉴스';
