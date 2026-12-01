# DB 구축

`src/main/resources/sql/` 의 스크립트를 순서대로 실행한다. 한글이 깨지지 않게 `--default-character-set=utf8mb4` 를 붙인다.

| 순서 | 파일 | 내용 |
|---|---|---|
| 0 (선택) | `00_create_user.sql` | root 로 실행, DB 계정 `ssafy` / `ssafy` 생성 (이미 있으면 생략) |
| 1 | `01_schema.sql` | 스키마 `ssafy_trip` + 제공 테이블 4개 (sidos, guguns, contenttypes, attractions) |
| 2 | `02_dump.sql` | 제공 데이터 (시도 17, 구군 234, 콘텐츠 유형 8, 관광지 50,915) |
| 3 | `03_enjoytrip.sql` | 콘텐츠 유형 39 이름 보정(음식점), 회원 테이블 `members`, 검색 인덱스, 테스트 계정 `ssafy` |
| 4 | `04_features.sql` | `members.role` + 관리자 계정, 게시판·댓글·공지·여행 계획·핫플레이스·좋아요·뉴스 테이블 |
| 5 | `05_sample_data.sql` | 화면 확인용 샘플 (회원 2, 게시글 6, 댓글 8, 공지 3, 계획 3, 핫플 6, 좋아요) |
| 6 | `06_qna.sql` | QnA 질문·답변 테이블 + 샘플 질문 3건 |
| 7 | `07_view_count.sql` | 조회수 : `view_logs` 테이블 + `hit`·`engaged_hit` 컬럼 |
| 8 | `08_admin.sql` | **관리자 분리(3단계)** : 관리 기록 테이블 `admin_logs` |
| 9 | `09_ai_chat.sql` | **AI 도우미 2.0(6단계)** : 대화·메시지·일정 초안 테이블 `ai_conversations`·`ai_messages`·`ai_itinerary_drafts` (총 10개 스크립트 `00`~`09`) |

```powershell
$m = "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe"
cmd /c "`"$m`" -ussafy -pssafy --default-character-set=utf8mb4 ssafy_trip < spring-project\src\main\resources\sql\04_features.sql"
cmd /c "`"$m`" -ussafy -pssafy --default-character-set=utf8mb4 ssafy_trip < spring-project\src\main\resources\sql\05_sample_data.sql"
```

- `04`, `05` 는 **한 번만** 실행한다 (다시 실행하면 이미 있는 테이블·계정 오류). 처음부터 다시 하려면 `ssafy_trip` 을 지우고 `01`부터 실행한다.
- 접속 정보 : `application.properties` → `jdbc:mysql://localhost:3306/ssafy_trip`, `ssafy` / `ssafy` (`DB_USERNAME`, `DB_PASSWORD` 환경변수로 바꿀 수 있음)
- 테스트 계정 : `ssafy / ssafy`, `traveler1 / traveler1234`, `seaview / seaview1234` (일반) · 관리자는 `04_features.sql` 의 초기 관리자 계정 (사용자 사이트가 아니라 `/admin/login` 으로 로그인)

## ERD

![ERD](ssafy_trip_erd.png)

```
sidos (sido_code) 1 ── N guguns (sido_code)
sidos (sido_code) 1 ── N attractions (area_code)
guguns (sido_code, gugun_code) 1 ── N attractions (area_code, si_gun_gu_code)
contenttypes      1 ── N attractions (content_type_id)
sidos (sido_code) 1 ── N members (sido_code)

members 1 ── N boards 1 ── N comments (members 1 ── N comments)
members 1 ── N notices
members 1 ── N plans 1 ── N plan_regions 1 ── N plan_items N ── 1 attractions
members 1 ── N hotplaces 1 ── N hotplace_likes N ── 1 members
contenttypes 1 ── N hotplaces
news (독립, sido_code 로 느슨하게 연결)
```

## 테이블

### members (회원)

| 컬럼 | 타입 | 제약 | 설명 |
|---|---|---|---|
| user_id | VARCHAR(20) | PK | 아이디 |
| user_name | VARCHAR(30) | NOT NULL | 이름 |
| user_pw | CHAR(64) | NOT NULL | 비밀번호 SHA-256 hex |
| email_id / email_domain | VARCHAR(50) | NOT NULL, UNIQUE(email_id, email_domain) | 이메일 |
| sido_code / gugun_code | INT | sido FK ON DELETE SET NULL | 관심 지역 |
| role | VARCHAR(10) | NOT NULL DEFAULT 'USER' | `USER` \| `ADMIN` (04) |
| join_date | DATETIME | DEFAULT CURRENT_TIMESTAMP | 가입일 |

### 신규 테이블 (04_features.sql)

| 테이블 | 핵심 컬럼 | 제약·인덱스 | 설명 |
|---|---|---|---|
| boards | board_id PK, user_id, title(100), content TEXT, hit, created_at, updated_at | FK members CASCADE, INDEX(created_at) | 공유게시판 F110 |
| comments | comment_id PK, board_id, user_id, content(500) | FK boards·members CASCADE | 게시판 댓글 |
| notices | notice_id PK, user_id, title, content, pinned, hit | FK members, INDEX(pinned, created_at) | 공지사항 F109 |
| plans | plan_id PK, user_id, title, start_date, end_date, budget, memo, is_public | FK members CASCADE, INDEX(user_id, start_date), INDEX(is_public, created_at) | 여행 계획 F104 |
| plan_items | item_id PK, plan_id, day_no, seq, attraction_no, visit_time, cost, memo | UNIQUE(plan_id, day_no, seq), FK plans CASCADE, FK attractions | 계획의 장소 (Day·순서) |
| hotplaces | hotplace_id PK, user_id, title, content_type_id, visit_date, description, image_path, original_name, latitude, longitude, address, sido_code, like_count | FK members CASCADE, FK contenttypes, INDEX(sido_code, content_type_id, created_at), INDEX(latitude, longitude) | 회원 핫플레이스 F105 |
| hotplace_likes | (hotplace_id, user_id) PK | FK hotplaces·members CASCADE | 좋아요 (중복 불가) |
| news | news_id PK, title, link, link_hash CHAR(64), source, summary, keyword, sido_code, published_at, crawled_at | UNIQUE(link_hash), INDEX(sido_code, published_at) | 관광 뉴스 F106 |

### QnA 테이블 (06_qna.sql, 11회차)

| 테이블 | 핵심 컬럼 | 제약·인덱스 | 설명 |
|---|---|---|---|
| qna_questions | qna_id PK, user_id, title(100), content TEXT, is_secret, hit, created_at, updated_at | FK members CASCADE, INDEX(created_at) | QnA 질문 F115 (상태는 컬럼 없이 답변 수로 계산) |
| qna_answers | answer_id PK, qna_id, user_id, content TEXT, created_at, updated_at | FK qna_questions·members CASCADE, INDEX(qna_id) | 관리자 답변 (질문당 여러 개 허용) |

### 조회수 (07_view_count.sql, 2단계)

| 테이블·컬럼 | 핵심 | 제약·인덱스 | 설명 |
|---|---|---|---|
| view_logs | log_id PK, target_type(BOARD/NOTICE/QNA/HOTPLACE/PLAN), target_id, viewer_key(`m:회원ID`/`s:세션ID`), slot_start(30분 구간 시작), viewed_at, engaged | UNIQUE(target_type, target_id, viewer_key, slot_start), INDEX(viewed_at) | 조회 기록. 같은 줄이 있으면 `INSERT IGNORE` 가 0 → 세지 않음. 7일 지나면 매일 04:10 삭제 |
| boards·notices·qna_questions | + engaged_hit | | 참여 조회수 (`hit` 는 기존 컬럼) |
| hotplaces·plans | + hit, engaged_hit | | 공개 조회수 · 참여 조회수 |

### 지역 블록·교통편·일정 (10_plan_regions.sql · 11_plan_transits.sql, 길 최적화)

| 테이블·컬럼 | 핵심 | 제약·인덱스 | 설명 |
|---|---|---|---|
| plan_regions | region_id PK, plan_id, day_no, seq, sido_code, gugun_code(시 단위면 NULL), mode(NULL = 계획 기본값) | UNIQUE(plan_id, day_no, seq), FK plans CASCADE | Day 안의 지역 블록 |
| plans | + default_mode(기본 TRANSIT), auto_walk(기본 1) | | 기본 이동 수단 · 가까우면 도보 |
| plan_items | + region_id, pinned, leg_mode | FK plan_regions CASCADE | 블록 · 최적화 고정 · 앞 장소에서 오는 구간 수단 |

| plan_transits (11_plan_transits.sql) | transit_id PK, plan_id, to_region_id, mode, from_key·to_key, from/to_id·name, carrier, vehicle_no, dep_time, arr_time, minutes, fare, from/to_lat·lng | UNIQUE(to_region_id), FK plans·plan_regions CASCADE | 지역 블록 사이 교통편 (고른 시점 값 스냅샷) |

| plan_items · plan_transits (12_leg_choice.sql) | + leg_choice · + in_choice, out_choice (TEXT, JSON) | | 구간마다 고른 경로 스냅샷 `{ ft, mode, label, minutes, fare, steps, path }` — ft(출발·도착 좌표)가 지금 구간과 다르면 화면이 자동으로 돌아감 |
| plans · plan_items (11) | + day_start(기본 09:00) · + stay_minutes(NULL = 유형별 기본) | | 일정 계산 |

기존 계획은 SQL 로 이관하지 않는다 : `region_id` 가 비어 있으면 서버가 조회할 때 묶어서 보여 주고, 저장하면 블록으로 저장된다.

`view_logs.target_id` 는 대상이 여러 테이블이라 FK 를 걸지 않는다 (대상이 지워져도 기록은 7일 뒤 자연 삭제).

### 관리 기록 (08_admin.sql, 3단계)

| 테이블 | 핵심 컬럼 | 제약·인덱스 | 설명 |
|---|---|---|---|
| admin_logs | log_id PK, admin_id(VARCHAR(20), `members.user_id` 와 같은 타입), action(30), target_type(20), target_id(40), summary(200), created_at | FK `admin_id` → `members(user_id)` (PK 만 참조), INDEX(created_at) | 관리자 쓰기 작업 감사 로그. 공지·답변·삭제·관광지·뉴스 수집·계정 추가·비밀번호 변경이 서비스에서 같은 트랜잭션으로 1행씩 기록. 대시보드 "최근 관리 기록" 에 10건 |

- 관리자 계정은 별도 테이블 없이 **`members` 의 `role='ADMIN'`** 을 그대로 쓴다 (`notices`·`qna_answers` 가 `members(user_id)` 를 FK 로 참조하므로). `members` 스키마는 바꾸지 않는다.
- 관리자 목록의 "만든 사람" 은 `admin_logs` 에서 `action='ACCOUNT_CREATE' AND target_id=<아이디>` 로 찾는다 (SQL 로 만든 초기 계정은 없음 → 빈 값).
- `08_admin.sql` 은 `CREATE TABLE IF NOT EXISTS` 라 다시 실행해도 안전하다. 관리자 계정은 `notices.user_id` FK 때문에 지울 수 없다 (삭제·비활성은 이후 단계).

### AI 대화 (09_ai_chat.sql, 6단계)

| 테이블 | 핵심 컬럼 | 제약·인덱스 | 설명 |
|---|---|---|---|
| ai_conversations | conversation_id CHAR(36) PK(UUID), user_id VARCHAR(20), title(100), created_at, updated_at | FK `user_id` → `members(user_id)` ON DELETE CASCADE, INDEX(user_id, updated_at) | 로그인 회원의 AI 대화. 제목은 첫 사용자 메시지 앞 30자 |
| ai_messages | message_id BIGINT PK AI, conversation_id, role ENUM(USER/ASSISTANT), content TEXT, draft_id CHAR(36) NULL, created_at | FK `conversation_id` → `ai_conversations` ON DELETE CASCADE, INDEX(conversation_id, message_id) | 사용자·도우미 글만 저장. `draft_id` 는 그 답변과 함께 만든 일정 초안 |
| ai_itinerary_drafts | draft_id CHAR(36) PK(UUID), conversation_id, body JSON, created_at | FK `conversation_id` → `ai_conversations` ON DELETE CASCADE, INDEX(conversation_id) | 일정 초안 본문(JSON) |

- 로그인 회원의 대화만 저장한다. 비로그인 대화·초안은 HttpSession 에만 있고, 로그인하면 회원 대화로 옮겨 저장된다.
- 회원이 탈퇴하면 대화 → 메시지·초안이 CASCADE 로 함께 지워진다. `ai_messages.draft_id` 는 FK 를 걸지 않는다.
- `09_ai_chat.sql` 은 `CREATE TABLE IF NOT EXISTS` 라 다시 실행해도 안전하다 (00 ~ 08 다음에 실행).

탈퇴 정책 : 회원이 탈퇴하면 게시글·댓글·계획·핫플·좋아요는 CASCADE 로 함께 지워지고, 핫플 사진 파일은 `MemberServiceImpl.withdraw` 가 경로를 먼저 조회해 두었다가 삭제 후 정리한다. 공지는 관리자 계정이 탈퇴하지 않으므로 RESTRICT.

## 주의

- `guguns.gugun_code` 는 시도마다 1부터 반복된다 → 구군 조인은 항상 `(sido_code, gugun_code)` 두 컬럼으로 하고, 짝 없는 관광지가 빠지지 않게 `LEFT JOIN` 한다.
- `attractions.first_image1` 은 VARCHAR(100) 이라 관리자 등록 시 사진 주소는 100자까지 (업로드 경로는 짧아서 안전).
- 뉴스 링크는 길어서 UNIQUE 를 걸 수 없어 `link_hash = SHA-256(link)` 로 중복을 막는다 (`INSERT IGNORE`).
- 업로드 사진은 DB 가 아니라 `${UPLOAD_DIR:./uploads}` 폴더에 저장하고 DB 에는 `/uploads/...` 웹 경로만 둔다 (`uploads/` 는 `.gitignore`).
