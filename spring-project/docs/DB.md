# DB 구축

`src/main/resources/sql/` 의 스크립트를 순서대로 실행한다. 한글이 깨지지 않게 `--default-character-set=utf8mb4` 를 붙인다.

| 순서 | 파일 | 내용 |
|---|---|---|
| 0 (선택) | `00_create_user.sql` | root 로 실행, DB 계정 `ssafy` / `ssafy` 생성 (이미 있으면 생략) |
| 1 | `01_schema.sql` | 스키마 `ssafy_trip` + 제공 테이블 4개 (sidos, guguns, contenttypes, attractions) |
| 2 | `02_sample.sql` 또는 `02_dump.sql` | 관광 데이터. 샘플은 관광지 2,513곳, 전체본은 50,915곳(공개 저장소에는 없음). 시도 17, 구군 234, 콘텐츠 유형 8은 같음 |
| 3 | `03_enjoytrip.sql` | 콘텐츠 유형 39 이름 보정(음식점), 회원 테이블 `members`, 검색 인덱스, 테스트 계정 `ssafy` |
| 4 | `04_features.sql` | `members.role` + 관리자 계정, 게시판·댓글·공지·여행 계획·핫플레이스·좋아요·뉴스 테이블 |
| 5 | `05_sample_data.sql` | 화면 확인용 샘플 (회원 2, 게시글 6, 댓글 8, 공지 3, 계획 3, 핫플 6, 좋아요) |
| 6 | `06_qna.sql` | QnA 질문·답변 테이블 + 샘플 질문 3건 |
| 7 | `07_view_count.sql` | 조회수 : `view_logs` 테이블 + `hit`·`engaged_hit` 컬럼 |
| 8 | `08_admin.sql` | **관리자 분리(3단계)** : 관리 기록 테이블 `admin_logs` |
| 9 | `09_ai_chat.sql` | **AI 도우미 2.0(6단계)** : 대화·메시지·일정 초안 테이블 `ai_conversations`·`ai_messages`·`ai_itinerary_drafts` |
| 10~12 | `10_plan_regions.sql` · `11_plan_transits.sql` · `12_leg_choice.sql` | **길 최적화** : 지역 블록·교통편·일정·고른 경로 (아래 해당 절) |
| 13 | `13_trip_room.sql` | **여행방(7단계)** : 방·멤버·대화·가능한 날·찜·할 일 테이블 7개 (총 14개 스크립트 `00`~`13`) |
| 21 | `21_return_leg.sql` | 마지막 장소 → 귀가지 구간 이동 방법 컬럼 (`plans.return_leg_mode`·`return_leg_choice`) |
| 22 | `22_plan_likes_popular.sql` | 14~21번 이후 적용. 계획 좋아요·운영자 추천과 인기 지역 기록을 추가한다. (처음엔 21번이었으나 번호가 겹쳐 22번으로 바꿈) |
| 23 | `23_room_manager.sql` | 여행방 공동 방장(MANAGER)·권한 요청 `room_permission_requests` |
| 24 | `24_route_cache.sql` | 길찾기 구간 경로 저장 `route_cache` (한 번 받은 경로를 계속 같은 경로선으로) |
| 25 | `25_plan_checklist.sql` | 개인 계획 준비물 체크리스트 테이블 `plan_checklists` |
| 26 | `26_room_expenses.sql` | 여행방 지출 기록·정산 테이블 `room_expenses`, `room_expense_shares` |
| 27 | `27_wishes_and_bookmarks.sql` | 여행방 찜 카카오 장소 확장(`room_wishes`) + 개인 찜 폴더(`bookmark_folders`, `bookmarks`) |
| 28 | `28_notifications.sql` | 인앱 알림 센터 테이블 `notifications` |
| 29 | `29_attraction_hours.sql` | 관광지 영업시간·휴무일 캐시 `attraction_hours` (관광공사 소개정보) |
| 30 | `30_notice_guest_plan.sql` | 공지 1번("서비스 이용 안내") 비로그인 여행 계획 문구 갱신 (조건부 UPDATE, 순서 무관) |
| 32 | `32_expense_receipt.sql` | 지출 영수증 사진 경로 컬럼 `room_expenses.receipt_path` (information_schema 검사, 다시 실행해도 안전) |
| 33 | `33_attraction_geo_idx.sql` | 관광지 지도 범위 조회용 `attractions(latitude, longitude)` 인덱스 (있으면 건너뜀) |
| 34 | `34_board_places.sql` | 게시글 장소 후기 : `boards.rating`(별점 1~5, NULL 가능) + 글↔관광지 태그 `board_places` (있으면 건너뜀) |
| 35 | `35_community_more.sql` | 화면 확인·시연용 샘플 보강(34번 이후 실행) : 회원 6명, 자유게시판 30건(장소 후기 18건은 태그·별점 포함), 댓글 100건 이상, 공지 6건, QnA 12건. 제목(회원은 아이디) 기준으로 건너뛰어 여러 번 실행해도 중복되지 않음. 추가 회원 비밀번호는 시연용 `sample1234` |
| 36 | `36_batch_briefing.sql` | 지역 여행 이슈 브리핑(F135). Batch JDBC 메타 9개와 업무 테이블 3개, 재실행 시 기존 시퀀스 ID 보존 |
| 37 | `37_sample_more.sql` | 시연 데이터 보강 : 공개 여행 계획, 커뮤니티·찜·취향·인기 지역, 여행방 |
| 38 | `38_plan_cost_extras.sql` | 계획 경비용 컬럼 : `plans.move_fare`·`move_fare_public`·`parking_cost`. **한 번만** 실행 |
| 39 | `39_privacy.sql` | `ai_conversations.room_id` 추가. 여행방에서 시작한 AI 대화의 멤버 권한 확인용. **한 번만** 실행 |
| 40 | `40_plan_private_stays.sql` | `plan_items` 장소 제약 변경. 위치를 가린 숙소를 저장할 수 있다. **한 번만** 실행 |

```powershell
$m = "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe"
cmd /c "`"$m`" -ussafy -pssafy --default-character-set=utf8mb4 ssafy_trip < spring-project\src\main\resources\sql\04_features.sql"
cmd /c "`"$m`" -ussafy -pssafy --default-character-set=utf8mb4 ssafy_trip < spring-project\src\main\resources\sql\05_sample_data.sql"
```

- `04`, `05` 는 **한 번만** 실행한다 (다시 실행하면 이미 있는 테이블·계정 오류). 처음부터 다시 하려면 `ssafy_trip` 을 지우고 `01`부터 실행한다.
- 접속 정보 : `application.properties` → `jdbc:mysql://localhost:3306/ssafy_trip`, `ssafy` / `ssafy` (`DB_USERNAME`, `DB_PASSWORD` 환경변수로 바꿀 수 있음)
- 테스트 계정 : `ssafy / ssafy`, `traveler1 / traveler1234`, `seaview / seaview1234` (일반) · 관리자는 `04_features.sql` 의 초기 관리자 계정 (사용자 사이트가 아니라 `/admin/login` 으로 로그인)

## 지역 여행 이슈 데일리 브리핑 (F135)

| 테이블 | 저장 내용과 키 |
|---|---|
| `BATCH_JOB_INSTANCE` | PK `JOB_INSTANCE_ID`, UK `(JOB_NAME, JOB_KEY)`. 발행일 `reportDate`가 식별 파라미터 |
| `BATCH_JOB_EXECUTION` | PK `JOB_EXECUTION_ID`, FK `JOB_INSTANCE_ID`. 실행마다 상태·시각·exit 정보 저장 |
| `BATCH_JOB_EXECUTION_PARAMS` | FK `JOB_EXECUTION_ID`. `reportDate`, 비식별 `cutoffKst` 등을 이름·타입·값으로 저장 |
| `BATCH_STEP_EXECUTION` | PK `STEP_EXECUTION_ID`, FK `JOB_EXECUTION_ID`. Tasklet 상태와 실행 카운터 |
| `BATCH_JOB_EXECUTION_CONTEXT`, `BATCH_STEP_EXECUTION_CONTEXT` | 각각 실행 ID가 PK 겸 FK. 브리핑 ID·지역 코드·건수 전달 |
| `BATCH_JOB_INSTANCE_SEQ`, `BATCH_JOB_EXECUTION_SEQ`, `BATCH_STEP_EXECUTION_SEQ` | `UNIQUE_KEY`에 고유 인덱스. 초기 한 행의 ID를 JDBC 메타 생성 시 증가 |
| `daily_briefings` | PK `briefing_id`, 각 UK `report_date`, `job_instance_id`. 기준 시각, 확정된 수집 건수, PDF 이름·SHA-256·게시 시각 |
| `daily_briefing_articles` | PK `(briefing_id, region_code, link_hash)`, UK `(briefing_id, region_code, rank_no)`, `briefing_id` FK 삭제 시 cascade. `region_code=0`은 전국, 양수는 수집 시도. NULL 순위는 미선정 후보, 양수는 최종 순위 |
| `daily_briefing_regions` | PK `(briefing_id, region_code)`, `briefing_id` FK 삭제 시 cascade. `PENDING`에서 `AI` 또는 `FALLBACK` 전환, 요약 텍스트 및 폴백 사유 저장 |

뉴스의 90일 정리는 `news`를 대상으로 한다. 브리핑은 제목·발췌·출처를 복사해 당시 근거를 보존한다. Batch 상태는 가장 최근 실행 메타에서 읽고, 업무 헤더는 발행일과 Job 인스턴스로 연결한다. PDF 파일은 외부 보고서 경로에 보존한다.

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

members 1 ── N trip_rooms (방장, RESTRICT)
members N ── N trip_rooms (trip_room_members)
trip_rooms 1 ── N room_messages · room_available_dates · room_tasks
trip_rooms 1 ── N room_wishes N ── 1 attractions
room_wishes 1 ── N room_wish_likes N ── 1 members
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
| plan_regions · plan_items (14_plan_uid.sql) | + uid CHAR(36) NOT NULL | UNIQUE(plan_id, uid) | 안정 ID : 저장(전체 교체)해도 유지, 공동 편집 op 가 가리키는 값. 기존 행은 `UUID()` 로 채움 |
| plans (16_day_plan.sql) | + day_starts VARCHAR(200) NULL | - | Day 별 출발 시각("10:00,,08:30" — 빈 칸 = day_start) |
| plan_items (17_custom_places.sql) | attraction_no → NULL 허용, + place_name, place_addr, place_lat, place_lng, place_sido, place_gugun, place_kind(PLACE·HOTEL), kakao_id | CHECK(관광지 또는 위치 둘 중 하나) | 직접 고른 위치 (카카오 검색·지도 찍기) — 조회는 attractions LEFT JOIN |
| plans · plan_transits (18_plan_endpoints.sql) | + origin TEXT, return_mode VARCHAR(5) 기본 'SAME', return_to TEXT · to_region_id → NULL 허용 | | 출발지·귀가지(위치 JSON, 귀가 SAME·PLACE·NONE), 귀가 교통편 = to_region_id NULL 행 하나 |
| plans (21_return_leg.sql) | + return_leg_mode VARCHAR(10) NULL, return_leg_choice TEXT NULL | | 마지막 장소 → 귀가지(같은 지역) 이동 수단·고른 경로. 장소 사이 구간은 도착 장소의 leg_mode·leg_choice 에 두지만 귀가지는 장소 행이 없어 계획에 둔다. NULL = 자동 |
| plans (38_plan_cost_extras.sql) | + move_fare INT NULL, move_fare_public INT NULL, parking_cost INT NULL | | 1인 기준 시내 교통비, 그중 출발지·귀가지 구간을 뺀 공개용 값, 예상 주차비 합계. 편집 화면이 계산해 저장할 때 보낸다. NULL = 아직 계산한 적 없음 |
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
| ai_itinerary_drafts | draft_id CHAR(36) PK(UUID), conversation_id, body JSON, created_at | FK `conversation_id` → `ai_conversations` ON DELETE CASCADE, INDEX(conversation_id) | 일정 초안 본문(JSON). `undated`가 빠진 기존 본문은 `false`로 읽는다. `undated=true`이면 시작·끝 날짜와 일차별 날짜·날씨는 `null`이다. |

- 로그인 회원의 대화만 저장한다. 비로그인 대화·초안은 HttpSession 에만 있고, 로그인하면 회원 대화로 옮겨 저장된다.
- 회원이 탈퇴하면 대화 → 메시지·초안이 CASCADE 로 함께 지워진다. `ai_messages.draft_id` 는 FK 를 걸지 않는다.
- `09_ai_chat.sql` 은 `CREATE TABLE IF NOT EXISTS` 라 다시 실행해도 안전하다 (00 ~ 08 다음에 실행).

### 여행방 (13_trip_room.sql, 7단계)

실행 : `mysql -ussafy -p --default-character-set=utf8mb4 --init-command="SET SESSION restrict_fk_on_non_standard_key=OFF" ssafy_trip < 13_trip_room.sql` (12 다음에 한 번만. `CREATE TABLE IF NOT EXISTS` 라 다시 실행해도 안전하다)

| 테이블 | 핵심 컬럼 | 제약·인덱스 | 설명 |
|---|---|---|---|
| trip_rooms | room_id CHAR(36) PK(UUID), owner_id, title(40), invite_token(64), status ENUM(PLANNING/CONFIRMED), date_window_start·end, trip_start·end, budget_per_person INT NULL, confirmed_proposal_id INT NULL, created_at, updated_at, activity_at DATETIME(3) | UNIQUE(invite_token), INDEX(owner_id), FK `owner_id` → `members` **RESTRICT** | 여행방. 날짜 후보 기간·정한 여행 날짜·1인 예산(NULL = 미정). `confirmed_proposal_id` 는 8단계(계획안·확정)용 빈 열이라 아직 FK 없음. `invite_token` 은 로그·문서에 남기지 않는다 |
| trip_room_members | (room_id, user_id) PK, role ENUM(OWNER/MANAGER/EDITOR), joined_at DATETIME(3), last_seen_at DATETIME(3) NULL | INDEX(user_id), FK `room_id` → trip_rooms CASCADE, FK `user_id` → members CASCADE | 방 멤버 (방장·공동 방장·편집자, 최대 20명은 서비스가 검사) |
| room_messages | message_id BIGINT PK AI, room_id, user_id NULL, kind ENUM(USER/SYSTEM), content(500), created_at | INDEX(room_id, message_id), FK room CASCADE, FK `user_id` → members SET NULL | 대화. 시스템 메시지("~님이 들어왔어요" 등)는 `user_id` NULL |
| room_available_dates | (room_id, user_id, day) PK | FK room CASCADE, FK user CASCADE | 멤버별 갈 수 있는 날 |
| room_wishes | wish_id PK AI, room_id, attraction_no, added_by NULL, memo(100) NULL, created_at | UNIQUE(room_id, attraction_no), FK room CASCADE, FK `attraction_no` → attractions CASCADE, FK `added_by` → members SET NULL | 방 찜 (같은 장소 중복 불가) |
| room_wish_likes | (wish_id, user_id) PK | FK wish CASCADE, FK user CASCADE | 찜 👍 |
| room_tasks | task_id PK AI, room_id, title(60), assignee_id NULL, done TINYINT(1), created_by NULL, created_at, updated_at | INDEX(room_id), FK room CASCADE, FK `assignee_id`·`created_by` → members SET NULL | 할 일 |

**외래 키 동작**

| 참조 | 동작 | 이유 |
|---|---|---|
| 방 삭제 → 멤버·대화·가능한 날·찜(→ 👍)·할 일 | CASCADE | 방에 딸린 데이터는 방과 함께 지운다 |
| 회원 탈퇴 → `trip_room_members`·`room_available_dates`·`room_wish_likes` | CASCADE | 그 사람의 참여 기록은 함께 지운다 |
| 회원 탈퇴 → `room_messages.user_id`·`room_wishes.added_by`·`room_tasks.assignee_id`·`created_by` | SET NULL | 대화·찜·할 일은 방의 기록이라 남기고, 화면에는 "탈퇴한 회원" 으로 보인다 |
| 회원 탈퇴 → `trip_rooms.owner_id` | **RESTRICT** | 방장이 사라진 방을 막기 위해, 탈퇴 전에 서비스가 먼저 방장을 넘기거나 방을 지우게 강제한다 |
| 관광지 삭제 → `room_wishes` | CASCADE | 없는 관광지를 가리키는 찜을 남기지 않는다 |

- **방장 탈퇴** : `MemberServiceImpl.withdraw` 가 회원 삭제 **전에** `RoomServiceImpl.handleWithdraw` 를 같은 트랜잭션으로 부른다. 방장이면 가장 먼저 들어온 다른 멤버(`joined_at` 순)에게 방장을 넘기고, 혼자 있던 방이면 방을 삭제한다. 그 뒤 모든 방에서 멤버로 빠진다(가능한 날·👍 삭제, 할 일 담당자 비움). 그래서 RESTRICT 에 걸리는 일은 서비스 오류가 있을 때뿐이다.
- 멤버가 방을 나가거나 내보내져도 그 사람이 남긴 대화·찜·할 일은 그대로 두고, 가능한 날·👍 만 지우고 담당 중이던 할 일은 담당자를 비운다.
- **`DATETIME(3)`(밀리초)** : `activity_at` · `last_seen_at` 은 "새 소식" 표시를 위한 비교(`activity_at > last_seen_at`)가 같은 초 안에서도 맞아야 하고, `joined_at` 은 같은 초에 들어온 두 사람 중 **먼저 들어온 사람**을 가려 방장 승계 순서를 정해야 해서 밀리초까지 저장한다. 나머지 `created_at`·`updated_at` 은 기존 스크립트처럼 `DATETIME`.
- 인원 20명 · 방장인 방 20개 · 찜·할 일 100개 같은 상한은 DB 제약이 아니라 서비스가 방 행을 `SELECT ... FOR UPDATE` 로 잠그고 센다 (동시에 21번째가 들어와도 초과 불가).

### 친구 (19_friends.sql)

| 테이블 | 핵심 컬럼 | 제약·인덱스 | 설명 |
|---|---|---|---|
| friendships | (user_lo, user_hi) PK, requester_id, status ENUM(PENDING/ACCEPTED), created_at, accepted_at NULL | CHECK `user_lo < user_hi`, CHECK `requester_id` ∈ 둘, INDEX(user_hi), FK 둘 다 → members **CASCADE** | 한 쌍은 한 줄 (A→B, B→A 요청이 따로 생기지 않음). 두 아이디의 작은 쪽·큰 쪽을 서비스가 정렬해 넣는다 (`FriendServiceImpl.pair`, 아이디 비교는 대소문자 무시 — DB 정렬 규칙과 같게). 거절·취소·끊기는 행 삭제 |

- 생성 열(`LEAST`·`GREATEST`)로 쌍을 만들면 그 기준 열에 CASCADE 외래 키를 걸 수 없어서(MySQL 제약), 정렬한 두 열을 그대로 기본 키로 쓴다.
- 친구 200명 · 보낸 대기 요청 50개는 서비스가 센다.

### 여행 취향 (20_taste.sql)

| 테이블 | 핵심 컬럼 | 제약 | 설명 |
|---|---|---|---|
| user_tastes | user_id PK, question_set TINYINT, answers VARCHAR(40), pace·active·nature·food·culture·budget TINYINT(-100~100), updated_at | FK → members **CASCADE** | 밸런스 게임 결과. 답 문자열(A·B·-)과, 서버가 답에서 계산한 축 점수를 같이 저장 (친구·여행방 합의 계산 때 다시 계산하지 않도록) |

### 계획 좋아요·운영자 추천·인기 지역 (22_plan_likes_popular.sql)

| 테이블 | 열 | 인덱스·제약 | 설명 |
|---|---|---|---|
| `plan_likes` | `plan_id`, `user_id`, `created_at` | PK `(plan_id, user_id)`, INDEX `(user_id)`, FK → `plans`·`members` CASCADE | 회원당 한 계획에 좋아요 한 건 |
| `plans` | `like_count INT NOT NULL DEFAULT 0`, `featured TINYINT(1) NOT NULL DEFAULT 0`, `featured_note VARCHAR(100) NULL` | | 좋아요 수 캐시, 운영자 추천 여부와 한 줄 추천. 비공개로 바꾸면 추천을 해제한다. |
| `region_interest_logs` | `log_id` BIGINT 자동 증가 PK, `sido_code`, `gugun_code`(선택), `source`, `created_at` | INDEX `(created_at, sido_code)` | `PLAN`, `AI`, `SEARCH`, `VIEW` 기록. 회원·세션 식별값을 저장하지 않는다. |

21번을 다시 실행하면 2026-12-09 이전의 `PLAN`·`AI` 기록을 기존 계획과 저장된 AI 초안에서 다시 채운다. 계획은 같은 시도가 여러 블록에 있어도 한 건으로 계산한다. 90일 이내의 원본만 채우고, 운영 중 보관 기간을 넘긴 기록은 매일 04:30(한국 시간)에 정리한다.

### 여행방 공동 방장·권한 요청 (23_room_manager.sql)

| 테이블 | 핵심 컬럼 | 제약·인덱스 | 설명 |
|---|---|---|---|
| `trip_room_members` | `role ENUM('OWNER','MANAGER','EDITOR')` (변경) | 기본값 `EDITOR` | 공동 방장(`MANAGER`) 추가 — 날짜 범위·여행 날짜·1인 예산 변경 가능. 방 이름·확정·방장 넘기기·내보내기·방 삭제·초대 링크 재발급은 방장(`OWNER`)만 유지 |
| `room_permission_requests` | `request_id` BIGINT AI PK, `room_id` CHAR(36), `user_id` VARCHAR(20), `status` ENUM(PENDING/APPROVED/REJECTED), `created_at`, `decided_at` NULL | INDEX `(room_id, status)`, FK `room_id` → `trip_rooms` CASCADE, FK `user_id` → `members` CASCADE | 일반 멤버(EDITOR)가 방장에게 공동 방장 권한을 요청한 기록. 방장 넘기기 시 이전 방장은 `EDITOR`, 새 방장(기존 `MANAGER` 포함)은 `OWNER`로 바뀐다 |

### 개인 계획 준비물 체크리스트 (25_plan_checklist.sql)

| 테이블 | 핵심 컬럼 | 제약·인덱스 | 설명 |
|---|---|---|---|
| `plan_checklists` | `item_id` INT AI PK, `plan_id` INT, `title` VARCHAR(60), `category` VARCHAR(20) NULL, `checked` TINYINT(1), `seq` INT, `created_at`, `updated_at` | INDEX `(plan_id, seq, item_id)`, FK `plan_id` → `plans` CASCADE | 개인 여행 계획의 준비물 체크리스트(계획당 최대 100개는 서비스가 검사). 계절·교통·동행 템플릿으로 한 번에 채우거나 직접 추가·체크·삭제한다 |

### 여행방 지출 기록·정산 (26_room_expenses.sql, 32_expense_receipt.sql)

| 테이블 | 핵심 컬럼 | 제약·인덱스 | 설명 |
|---|---|---|---|
| `room_expenses` | `expense_id` INT AI PK, `room_id` CHAR(36), `payer_id` VARCHAR(20) NULL, `payer_name` VARCHAR(30) NULL, `title` VARCHAR(80), `category` VARCHAR(20), `amount` INT, `spent_date` DATE NULL, `memo` VARCHAR(150) NULL, `receipt_path` VARCHAR(255) NULL, `created_by` VARCHAR(20) NULL, `created_at`, `updated_at` | INDEX `(room_id, spent_date, expense_id)`, FK `room_id` → `trip_rooms` CASCADE, FK `payer_id`·`created_by` → `members` SET NULL | 여행방 실제 지출 기록(방당 최대 200건은 서비스가 검사). 확정된 방에서도 기록·정산할 수 있다. `receipt_path`는 영수증 사진 웹 경로(`/uploads/receipts/...`, 32번에서 추가), 지출을 지우면 파일도 지운다 |
| `room_expense_shares` | `(expense_id, user_id)` PK, `share_amount` INT | INDEX `(user_id)`, FK `expense_id` → `room_expenses` CASCADE, FK `user_id` → `members` CASCADE | 지출 1건에 대한 멤버별 몫(기본 N분의 1 자동 분배, 합계는 `amount`와 일치) |

### 여행방 카카오 장소 찜 확장·개인 찜 폴더 (27_wishes_and_bookmarks.sql)

| 테이블 | 핵심 컬럼 | 제약·인덱스 | 설명 |
|---|---|---|---|
| `room_wishes` (확장) | `attraction_no` INT NULL(변경), `+ kakao_place_id` VARCHAR(30) NULL, `place_name`(100), `place_addr`(200), `place_lat`, `place_lng`, `place_sido`, `place_gugun`, `place_kind`(10) | UNIQUE `(room_id, attraction_no)`, UNIQUE `(room_id, kakao_place_id)`, CHECK (관광지 또는 카카오 장소 필수) | 관광지 DB에 없는 카카오 장소(식당·카페·숙소)도 여행방 찜에 직접 저장한다 |
| `bookmark_folders` | `folder_id` INT AI PK, `user_id` VARCHAR(20), `name` VARCHAR(40), `is_default` TINYINT(1), `created_at` | UNIQUE `(user_id, name)`, INDEX `(user_id, is_default DESC, folder_id)`, FK `user_id` → `members` CASCADE | 개인 찜 폴더(회원당 최대 20개, 기본 폴더 `기본 찜` 자동 생성·삭제 불가) |
| `bookmarks` | `bookmark_id` INT AI PK, `folder_id` INT, `user_id` VARCHAR(20), `target_type` VARCHAR(12), `attraction_no` NULL, `hotplace_id` NULL, `kakao_place_id` NULL, `place_name`·`place_addr`·`place_lat`·`place_lng`·`place_sido`·`place_gugun`·`place_kind`, `memo`(100), `created_at` | UNIQUE `(folder_id, attraction_no)`·`(folder_id, hotplace_id)`·`(folder_id, kakao_place_id)`, INDEX `(user_id, folder_id, bookmark_id DESC)`, FK CASCADE | 개인 찜 장소(관광지·핫플·카카오 장소를 `room_wishes`와 같은 장소 표현으로 저장, 회원당 최대 200건) |

### 인앱 알림 센터 (28_notifications.sql)

| 테이블 | 핵심 컬럼 | 제약·인덱스 | 설명 |
|---|---|---|---|
| `notifications` | `notification_id` BIGINT AI PK, `user_id` VARCHAR(20), `type` VARCHAR(30), `title` VARCHAR(100), `body` VARCHAR(250) NULL, `link` VARCHAR(200) NULL, `actor_id` VARCHAR(20) NULL, `is_read` TINYINT(1), `created_at` | INDEX `(user_id, is_read, notification_id DESC)`, INDEX `(user_id, notification_id DESC)`, FK `user_id` → `members` CASCADE | 친구 요청·방 초대·권한 요청·재촉·QnA 답변·내 글 댓글 알림. 실시간 푸시 없이 헤더 배지(페이지 이동·60초 주기)로 안 읽은 개수를 조회한다 |

### 관광지 영업시간·휴무일 캐시 (29_attraction_hours.sql)

| 테이블 | 핵심 컬럼 | 제약·인덱스 | 설명 |
|---|---|---|---|
| `attraction_hours` | `attraction_no` INT PK, `content_id` INT NULL, `open_hours` VARCHAR(300) NULL, `rest_date` VARCHAR(200) NULL, `break_time` VARCHAR(120) NULL, `closed_days` VARCHAR(30) NULL, `fetched_at` DATETIME, `status` VARCHAR(16) (`OK`\|`EMPTY`) | INDEX `(fetched_at)`, FK `attraction_no` → `attractions(no)` CASCADE | 한국관광공사 `detailIntro2`에서 조회한 영업·이용시간, 휴무일 안내, 브레이크타임(`HH:mm~HH:mm`), 정기 휴무 요일 CSV(`MON,TUE` 등)를 캐시한다 (`OK` 30일·`EMPTY` 7일). API 키·권한이 없으면 경고 없이 생략한다 |

### 장소 후기 (34_board_places.sql)

| 테이블 | 핵심 컬럼 | 제약·인덱스 | 설명 |
|---|---|---|---|
| `boards` (컬럼 추가) | `rating` TINYINT NULL | — | 별점 1~5. 장소를 태그한 글에서만 의미가 있고(서비스가 태그 없는 글의 별점은 버린다) 안 남기면 NULL |
| `board_places` | `board_id` INT, `attraction_no` INT | PK `(board_id, attraction_no)`, INDEX `(attraction_no)`, FK `board_id` → `boards` CASCADE, FK `attraction_no` → `attractions(no)` CASCADE | 글에 태그한 관광지(글 하나에 최대 5곳은 서비스에서 지킨다). 장소 상세의 "다녀온 사람들 후기"·평균 별점은 이 표를 `boards` 와 조인해 집계한다 |

탈퇴 정책 : 회원이 탈퇴하면 게시글·댓글·계획·핫플·좋아요는 CASCADE 로 함께 지워진다. `MemberServiceImpl.withdraw`가 관련 계획의 좋아요 수를 다시 계산하고, 경로를 미리 조회한 핫플 사진 파일도 정리한다. 공지는 관리자 계정이 탈퇴하지 않으므로 RESTRICT.

## 주의

- `guguns.gugun_code` 는 시도마다 1부터 반복된다 → 구군 조인은 항상 `(sido_code, gugun_code)` 두 컬럼으로 하고, 짝 없는 관광지가 빠지지 않게 `LEFT JOIN` 한다.
- `attractions.first_image1` 은 VARCHAR(100) 이라 관리자 등록 시 사진 주소는 100자까지 (업로드 경로는 짧아서 안전).
- 뉴스 링크는 길어서 UNIQUE 를 걸 수 없어 `link_hash = SHA-256(link)` 로 중복을 막는다 (`INSERT IGNORE`).
- 업로드 사진은 DB 가 아니라 `${UPLOAD_DIR:./uploads}` 폴더에 저장하고 DB 에는 `/uploads/...` 웹 경로만 둔다 (`uploads/` 는 `.gitignore`).

### 길찾기 구간 경로 저장 (24_route_cache.sql)

| 테이블 | 핵심 컬럼 | 제약·인덱스 | 설명 |
|---|---|---|---|
| `route_cache` | `cache_key` VARCHAR(100) PK, `body` MEDIUMTEXT, `created_at` | PK `cache_key` | 카카오가 준 구간 경로(`RouteLeg` JSON : 수단·시간·거리·요금·경로선). 키는 `수단:출발 위도,경도>도착 위도,경도`(소수 5자리). 한 번 받은 경로는 서버를 다시 켜도 그대로 써서 편집·계획 보기·홈 예시 계획이 같은 경로선을 보여 준다. 실패·추정값·"경로 없음"은 저장하지 않는다 |
