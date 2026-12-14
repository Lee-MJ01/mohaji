# EnjoyTrip — 공공데이터 기반 여행 서비스

> 한국관광공사 관광정보로 **지역 관광지를 찾고 → 여행 계획을 세우고 → 다녀온 곳을 나누는** 웹 서비스입니다.

- **서버** : Spring Boot 4 + MyBatis 로 만든 REST API (JSON)
- **화면** : Vue 3 SPA (Vite) — 새로고침 없이 화면이 바뀌고, 빌드 결과를 Spring 서버가 함께 서빙합니다
- **AI 여행 도우미** : Spring AI 로 관광지·날씨·충전소·뉴스를 조회한 뒤 **조회한 자료로만** 답합니다
- **외부 API 키가 하나도 없어도** 서버와 모든 화면이 동작합니다 (날씨는 안내 문구, 충전소는 샘플 데이터, AI 는 규칙 기반 모드)

![메인](spring-project/docs/screenshots/vue_01_main.jpg)

| 회차 | 한 일 | 상세 문서 |
|---|---|---|
| 7회차 Web Spring PJT | Servlet/JSP → **Spring Boot + MyBatis + REST API**, 명세 기능 F101~F114 + 관리자 Usecase | [`DEV_PLAN.md`](spring-project/docs/DEV_PLAN.md) · [`IMPLEMENTATION_GUIDE.md`](spring-project/docs/IMPLEMENTATION_GUIDE.md) |
| **11회차 Web Vuejs PJT** | 화면 전체를 **Vue 3 SPA (Vite)** 로 전환, 필수 기능 **QnA 게시판 (F115)** 추가 | [`VUE_DEV_PLAN.md`](spring-project/docs/VUE_DEV_PLAN.md) |
| 12회차 Spring AI | **AI 여행 도우미** — Tool 호출, 서버 주도 Planner (F1201~F1209) | [`SPRING_AI_DEV_PLAN.md`](spring-project/docs/SPRING_AI_DEV_PLAN.md) · [`AI_RESULTS.md`](spring-project/docs/AI_RESULTS.md) · [`AI_REPORT.md`](spring-project/docs/AI_REPORT.md) |
| **프로젝트 기획** | 서비스 이름 **뭐하지**로 변경. 요구사항·인수 조건, 유스케이스, 화면 설계, WBS·간트 차트를 한 문서(SSOT)로 정리 | [`PROJECT_SPEC.md`](spring-project/docs/planning/PROJECT_SPEC.md) |

**명세서 산출물(1.5) 대응** : ① README.md — 이 문서 · ② 개선된 요구사항 목록 — [2장](#2-요구사항-목록) · ③ 소스코드 — `frontend/`, `spring-project/` · 실행 화면 캡처 — [10장](#10-실행-화면)

**기획 회차 산출물 대응** : ① README.md — 이 문서 · ② WBS — [PROJECT_SPEC 6-1](spring-project/docs/planning/PROJECT_SPEC.md#6-1-wbs-작업-분해-목록) · ③ 간트 차트 — [6-2](spring-project/docs/planning/PROJECT_SPEC.md#6-2-간트-차트-mermaid) · ④ 유스케이스 다이어그램 — [2장](spring-project/docs/planning/PROJECT_SPEC.md#2-유스케이스-다이어그램) · ⑤ 화면 설계 — [3장](spring-project/docs/planning/PROJECT_SPEC.md#3-화면-설계) + [Figma](https://www.figma.com/design/mk8SI0fMG5J0dMM7AVihkw)

---

## 목차

0. [빠르게 실행하기 (Quick Start)](#0-빠르게-실행하기-quick-start)
1. [기술 스택](#1-기술-스택)
2. [요구사항 목록](#2-요구사항-목록)
3. [아키텍처](#3-아키텍처)
4. [프로젝트 구조](#4-프로젝트-구조)
5. [클래스 다이어그램](#5-클래스-다이어그램)
6. [REST API 요약](#6-rest-api-요약)
7. [DB](#7-db)
8. [주요 기능 상세](#8-주요-기능-상세) — QnA · 여행 계획 · 조회수 · AI 여행 도우미
9. [실행 상세 · 환경변수 · 테스트 · 문제 해결](#9-실행-상세)
10. [실행 화면](#10-실행-화면)
11. [디자인 — "포스트카드"](#11-디자인--포스트카드)
12. [구현하며 신경 쓴 점](#12-구현하며-신경-쓴-점)
13. [알려진 한계](#13-알려진-한계)
14. [문서 목록](#14-문서-목록)

---

## 0. 빠르게 실행하기 (Quick Start)

처음 받은 사람이 http://localhost:8080 에서 화면을 보기까지의 순서입니다. 명령은 Windows PowerShell 기준이고, macOS·Linux 는 [9.1](#91-macos--linux-에서-db-구축) 을 보세요.

### 0.1 준비물

| 도구 | 버전 | 확인 명령 | 비고 |
|---|---|---|---|
| JDK | **21** | `java -version` | Maven 은 설치하지 않아도 됩니다 (저장소의 Maven Wrapper `mvnw` 사용) |
| Node.js | **20.19 이상** (22 LTS 권장) | `node -v` | Vite 8 의 최소 버전 |
| MySQL | **8.x** | MySQL Workbench 또는 `mysql --version` | `localhost:3306` 에서 실행 중이어야 합니다 |
| Git | 아무 버전 | `git --version` | |

외부 API 키는 **필요 없습니다.** (있으면 날씨·실시간 충전소·AI 답변이 켜집니다 → [9.3](#93-환경변수-모두-선택))

### 0.2 내려받기

```powershell
git clone <이 저장소 주소> enjoytrip
cd enjoytrip
```

저장소 루트에는 `frontend/`(Vue) 와 `spring-project/`(Spring Boot) 두 폴더가 있습니다. 이후 명령은 모두 **저장소 루트**에서 시작합니다.

### 0.3 DB 만들기

`spring-project/src/main/resources/sql/` 의 스크립트 21개를 **번호 순서대로 한 번씩** 실행합니다. 스크립트 안에 `CREATE SCHEMA` · `USE ssafy_trip` 이 들어 있어서 DB 를 미리 만들 필요는 없습니다.

| 순서 | 파일 | 실행 계정 | 내용 |
|---|---|---|---|
| 1 | `00_create_user.sql` | **root** | DB 계정 `ssafy` / `ssafy` 생성 (이미 있으면 건너뜀) |
| 2 | `01_schema.sql` | ssafy | `ssafy_trip` DB 와 제공 테이블 (시도·구군·유형·관광지) |
| 3 | `02_dump.sql` | ssafy | 관광지 데이터 50,915건 (**15MB**, 1~2분) |
| 4 | `03_enjoytrip.sql` | ssafy | 회원 테이블, 검색 인덱스, 테스트 계정 `ssafy` |
| 5 | `04_features.sql` | ssafy | 초기 관리자 계정, 게시판·공지·여행 계획·핫플·뉴스 테이블 |
| 6 | `05_sample_data.sql` | ssafy | 화면 확인용 샘플 (회원 2명, 글·댓글·공지·계획·핫플) |
| 7 | `06_qna.sql` | ssafy | **QnA 테이블** + 샘플 질문 3건 (답변 완료·대기·비밀) |
| 8 | `07_view_count.sql` | ssafy | **조회수** : 조회 기록 테이블 `view_logs` + 게시판·공지·QnA·핫플·계획의 `hit`·`engaged_hit` 컬럼 |
| 9 | `08_admin.sql` | ssafy | **관리자 분리** : 관리 기록 테이블 `admin_logs` |
| 10 | `09_ai_chat.sql` | ssafy | **AI 도우미 2.0** : 대화·메시지·일정 초안 테이블 (`ai_conversations`·`ai_messages`·`ai_itinerary_drafts`) |
| 11 | `10_plan_regions.sql` | ssafy | **지역 블록** : `plan_regions` + 계획 기본 이동 수단·장소 고정·구간 수단 컬럼 |
| 12 | `11_plan_transits.sql` | ssafy | **교통편·일정** : 지역 블록 사이 열차·버스·항공·자동차 (`plan_transits`, 역 좌표) + 하루 시작 시각·장소별 머무는 시간 |
| 13 | `12_leg_choice.sql` | ssafy | **이동 방법 고르기** : 구간마다 고른 경로(대중교통 노선·자동차·도보) 저장 |
| 14 | `13_trip_room.sql` | ssafy | **여행방** : 방·멤버·대화·가능한 날·찜·할 일 테이블 7개 (`trip_rooms` 외). 외래 키 오류가 나면 `--init-command="SET SESSION restrict_fk_on_non_standard_key=OFF"` 를 붙여 실행 |
| 15 | `14_plan_uid.sql` | ssafy | **계획 안정 ID** : 지역 블록·장소 `uid`(UUID, 저장해도 유지 — 여행방 공동 편집 준비), 기존 행은 `UUID()` 로 채움 |
| 16 | `15_room_proposals.sql` | ssafy | 여행방 계획안, 투표, 편집 재전송 기록과 개인 복사본 연결 |
| 17 | `16_day_plan.sql` | ssafy | **Day 별 출발 시각** : `plans.day_starts`(Day 별 "HH:mm", 편집기 시간표 보기). |
| 18 | `17_custom_places.sql` | ssafy | **직접 고른 위치** : 관광지가 아닌 곳(숙소·친구 집 등)을 계획 장소로 저장 (`plan_items` 위치 열) |
| 19 | `18_plan_endpoints.sql` | ssafy | **출발지·귀가지** : `plans.origin`·`return_mode`·`return_to` + 귀가 교통편(`plan_transits.to_region_id` NULL 허용). 개인 계획 전용, 남에게는 안 보임 |
| 20 | `19_friends.sql` | ssafy | **친구** : `friendships` (요청·수락, 한 쌍 한 줄). 친구는 여행방에 링크 없이 바로 넣을 수 있음 |
| 21 | `20_taste.sql` | ssafy | **여행 취향** : `user_tastes` (밸런스 게임 답과 6개 축 점수) |
| 22 | `21_return_leg.sql` | ssafy | **귀가 구간 이동 방법** : `plans.return_leg_mode`·`return_leg_choice` (마지막 장소 → 같은 지역 귀가지) |
| 23 | `22_plan_likes_popular.sql` | ssafy | **계획 좋아요·운영자 추천·인기 지역** : `plan_likes`, `region_interest_logs`, `plans.like_count`·`featured` |
| 24 | `23_room_manager.sql` | ssafy | **여행방 공동 방장** : `trip_room_members.role` 에 MANAGER, `room_permission_requests` |
| 25 | `24_route_cache.sql` | ssafy | **길찾기 경로 저장** : `route_cache` (한 번 받은 경로를 계속 같은 경로선으로, 다시 실행해도 됨) |

**방법 A — MySQL Workbench (가장 쉬움)** : root 로 접속 → *File → Run SQL Script…* → 위 순서대로 파일을 하나씩 선택 → *Default Character Set* 을 `utf8mb4` 로 두고 *Run*. (Workbench 에서는 모두 root 로 실행해도 됩니다.)

**방법 B — 명령줄** : `mysql` 이 PATH 에 없으면 첫 줄로 추가합니다(설치 경로가 다르면 바꾸세요). 한글이 깨지지 않도록 `cmd /c "... < 파일"` 로 넣고 `--default-character-set=utf8mb4` 를 붙입니다 (PowerShell 파이프 `|` 는 한글을 깨뜨릴 수 있습니다).

```powershell
$env:Path += ";C:\Program Files\MySQL\MySQL Server 8.0\bin"
cd spring-project\src\main\resources\sql
cmd /c "mysql -uroot -p --default-character-set=utf8mb4 < 00_create_user.sql"
foreach ($f in "01_schema","02_dump","03_enjoytrip","04_features","05_sample_data","06_qna","07_view_count","08_admin","09_ai_chat","10_plan_regions","11_plan_transits","12_leg_choice","13_trip_room","14_plan_uid","15_room_proposals","16_day_plan","17_custom_places","18_plan_endpoints","19_friends","20_taste","21_return_leg","22_plan_likes_popular","23_room_manager","24_route_cache") { cmd /c "mysql -ussafy -pssafy --default-character-set=utf8mb4 < $f.sql"; if ($LASTEXITCODE) { "실패: $f"; break } }
cd ..\..\..\..\..
```

**확인** — 아래 결과가 `50915` 면 성공입니다.

```powershell
cmd /c "mysql -ussafy -pssafy -e ""SELECT COUNT(*) FROM ssafy_trip.attractions"""
```

> 다시 설치할 때는 `DROP DATABASE ssafy_trip;` 후 `01` 부터 다시 실행하세요. 계획·핫플이 관광지를 참조하고 있어서 `01` 만 다시 돌리면 외래 키 오류가 납니다.
> 계정을 `ssafy` 가 아닌 다른 이름으로 쓰려면 [9.3](#93-환경변수-모두-선택) 의 `DB_USERNAME` · `DB_PASSWORD` 를 지정합니다.

### 0.4 화면 빌드

```powershell
cd frontend
npm install
npm run build
cd ..
```

`frontend/dist/` 가 만들어집니다. 서버는 이 폴더를 화면으로 서빙하므로 **이 단계를 빼면 8080 에 빈 화면/404 가 나옵니다.** (`dist` 는 Git 에 올리지 않습니다.)

### 0.5 서버 실행

```powershell
cd spring-project
.\mvnw spring-boot:run
```

처음에는 Maven 과 의존성을 내려받느라 몇 분 걸립니다. 로그에 `Started SpringProjectApplication` 이 보이면 준비 완료입니다 (종료는 `Ctrl + C`).
STS / IntelliJ 를 쓴다면 `spring-project` 폴더를 Maven 프로젝트로 import 한 뒤 `SpringProjectApplication` 을 실행해도 됩니다 (작업 폴더가 `spring-project/` 여야 `../frontend/dist` 를 찾습니다).

### 0.6 접속 · 둘러보기

http://localhost:8080 에 접속합니다.

| 구분 | 아이디 / 비밀번호 |
|---|---|
| 일반 회원 | `ssafy` / `ssafy` · `traveler1` / `traveler1234` · `seaview` / `seaview1234` |
| 관리자 | `04_features.sql` 의 초기 관리자 계정 — **사용자 사이트(`/members/login`)가 아니라 `http://localhost:8080/admin/login`** 에서 로그인 (첫 로그인 후 비밀번호 변경 권장) |

처음이라면 이 순서로 눌러 보면 주요 기능을 모두 볼 수 있습니다.

1. **관광지 찾기** — 시·도 "부산" → 유형 스티커 "숙박" → 카드를 누르면 상세(날씨·일출일몰·사진·근처 탭)
2. `ssafy` 로 로그인 → **여행 계획** 새로 만들기 → 관광지 검색해 Day 에 추가 → 장소를 **드래그**해 순서·Day 변경 → 저장
3. **QnA** → 질문 작성 (🔒 비밀 질문 체크 가능) → 로그아웃 후 `/admin/login` 에서 관리자로 로그인 → **QnA 답변** 메뉴에서 같은 질문에 답변 등록 → 상태가 "답변 완료"로 바뀜
4. `seaview` 로 로그인해 🔒 표시된 남의 비밀 질문을 열면 "작성자만 볼 수 있어요" 안내 후 목록으로 돌아감
5. **AI 도우미** — "부산 해운대 근처 관광지랑 날씨, 충전소 알려줘" (키가 없으면 플래너 규칙 모드로 조회 결과를 정리)
6. **관리자 화면** (`/admin/login`) — 대시보드(통계·최근 관리 기록), 공지 관리, 콘텐츠 관리, 관광지 관리, 뉴스 수집, 관리자 계정 추가

실행이 안 되면 [9.6 문제 해결](#96-문제-해결) 을 보세요.

---

## 1. 기술 스택

| 구분 | 사용 기술 |
|---|---|
| Back-End | Java 21, Spring Boot 4.1.2 (Spring MVC), MyBatis (mybatis-spring-boot-starter 4.0.0), Lombok, Bean Validation |
| Front-End | Vue 3.5 (`<script setup>`), Vite 8, Vue Router 5 (history 모드·라우트 지연 로딩), Pinia 4, axios 1.21 |
| AI | Spring AI 2.0.2 (`spring-ai-starter-model-openai`) + SSAFY GMS (OpenAI 호환) — 코드는 `ChatClient` 인터페이스만 사용 |
| DB | MySQL 8.x (`ssafy_trip`, 계정 `ssafy` / `ssafy`) |
| 지도 · 드래그 | Leaflet 1.9 + OpenStreetMap (키 불필요) · SortableJS 1.15 |
| 크롤링 · JSON | Jsoup 1.18 (Google 뉴스 RSS) · Jackson 3 (`tools.jackson.databind`, Spring Boot 4 기본) |
| 외부 API | OpenWeatherMap (날씨), 공공데이터포털 — 한국환경공단 전기차 충전소, 한국관광공사 국문 관광정보(사진) |
| 테스트 | JUnit 5 · Mockito · Spring Boot Test / Vitest 5 · Vue Test Utils (jsdom) |
| 빌드 · 도구 | Maven (Wrapper 포함) · npm, STS 5 · VS Code |

---

## 2. 요구사항 목록

명세서의 요구사항 예시(F101~F114, NF101~NF104)를 검토해 상세를 구체화하고, 11회차 필수 기능 **QnA 게시판(F115)** 과 SPA 내비게이션(F117), 12회차 AI 도우미(F116), 보안·안정성 비기능 요구사항(NF105·NF106)을 추가했습니다.

### 2.1 기능적 요구사항

| 번호 | 분류 | 요구사항명 | 요구사항 상세 | 우선순위 | 구현 |
|---|---|---|---|---|---|
| F101 | 여행 | 지역별 관광지 정보 | 시·도 / 구·군 선택, 카드와 지도 마커 연동, 메인에 시·도별 관광지 수 | 필수 | ✅ |
| F102 | 여행 | 관광지·숙박·음식점 조회 | 콘텐츠 유형 스티커 필터 | 필수 | ✅ |
| F103 | 여행 | 문화시설·공연·여행코스·쇼핑 조회 | 유형 필터 + 이름 검색 + 페이징, 검색 조건은 주소와 동기화 | 필수 | ✅ |
| F104 | 여행 | 여행 계획 경로 설정 | Day 별 일정·방문 시각·비용·메모·예산 게이지, 관광지 검색해 지도에 추가, **드래그앤드롭으로 순서·Day 이동**, 번호 핀 + Day 색 경로선 + 직선 이동거리, 공개 공유, 관광지에서 "계획에 담기" | 추가 | ✅ |
| F105 | 여행 | 회원 hotplace 등록 | 사진 업로드(검증), 지도 클릭 위치, 다녀온 날·유형·설명, 스크랩북 목록, 좋아요, 인기순 | 추가 | ✅ |
| F106 | 여행 | 관광지 뉴스 크롤링 | Google 뉴스 RSS 를 6시간마다 수집(+관리자 수동 수집), 중복 방지, 지역 필터·검색 | 심화 | ✅ |
| F107 | 회원 | 회원 관리 | 가입(아이디 중복 확인·관심 지역), 조회, 수정, 탈퇴(작성 데이터·사진 정리) | 필수 | ✅ |
| F108 | 회원 | 로그인 관리 | 로그인·로그아웃, 아이디 찾기, 비밀번호 재발급, 비밀번호 변경, 아이디 저장 | 필수 | ✅ |
| F109 | 커뮤니티 | 공지사항 | 관리자 등록·수정·삭제, 상단 고정, 사용자 조회·검색 | 심화 | ✅ |
| F110 | 커뮤니티 | 공유게시판 | 글 CRUD, 작성자 권한, 검색(제목·내용·작성자), 페이징, 댓글, 조회수 | 심화 | ✅ |
| F111 | 기타 | 관광지 날씨 | 5일 일별 날씨(30분 캐시), 여행 계획 보기에서 여행 기간 날씨 | – | ✅ |
| F112 | 기타 | 관광지 사진 | 대표 사진 + 반경 3km 회원 핫플 사진 + 관광공사 사진(키 있을 때) + 라이트박스 | – | ✅ |
| F113 | 기타 | 일출·일몰 | 외부 API 없이 좌표로 계산(NOAA 근사, ±2분), 해 위치 아크 | – | ✅ |
| F114 | 기타 | 전기차 충전소 | 시도·내 위치 기준 충전소 지도·목록, 대기·충전중·점검 상태 핀, 5분 캐시 | – | ✅ |
| **F115** | 커뮤니티 | **QnA 게시판** (11회차) | 회원 질문 등록·수정·삭제, **관리자 답변**, 답변 대기/완료 상태, **비밀 질문**, 검색·상태 필터·페이징·조회수 → [8.1](#81-qna-게시판-f115) | **필수** | ✅ |
| F116 | 기타 | AI 여행 도우미 (12회차) | 관광지·날씨·충전소·뉴스·내 정보를 Tool 로 조회해 자료로만 답변, 3가지 실행 모드 → [8.4](#84-ai-여행-도우미-12회차) | 추가 | ✅ |
| F117 | 공통 | SPA 내비게이션 (11회차) | 새로고침 없는 화면 이동, 뒤로가기·주소 공유, 로그인·관리자 화면 가드, 로그인 후 원래 화면 복귀 | 필수 | ✅ |
| F118 | 커뮤니티 | 조회수 (2단계) | 유튜브식 2단계 집계 : 공개 조회수(30분 중복 제거·봇 제외) + 10초 이상 읽은 참여 조회수, 게시판·공지·QnA·핫플·공개 계획, 많이 본 순 정렬 → [8.3](#83-조회수--유튜브식-2단계-집계) | 추가 | ✅ |
| F119 | 커뮤니티 | 여행방 1부 (7단계) | 링크로 친구를 초대하는 방(최대 20명) : **실시간 대화**, 날짜 맞추기(가능한 날 겹침), 장소 찜·👍, 할 일, 1인 예산, 방장·편집자 권한, 접속 중 표시 → [`API.md`](spring-project/docs/API.md#여행방-f119-7단계) | 추가 | ✅ |
| F120 | 기타 | AI 일정 저장 (8-1단계) | AI 도우미가 만든 일정 초안을 버튼 한 번으로 내 여행 계획(비공개)으로 저장, 저장 후 "계획 열기". 비로그인은 로그인 후 저장 → [`API.md`](spring-project/docs/API.md#ai-여행-도우미-20-6단계--대화일정-초안) | 추가 | ✅ |
| 관리자 | Usecase | 관광지 등록 | 관리자만 관광지 등록·수정·삭제(계획에 담긴 곳은 삭제 불가), 사진 URL 또는 업로드, 지도 클릭 좌표, 통계 대시보드 | – | ✅ |

12회차 Spring AI 요구사항(F1201~F1209)은 [8.4](#84-ai-여행-도우미-12회차) 에 따로 정리했습니다.

### 2.2 비기능적 요구사항

| 번호 | 분류 | 요구사항명 | 적용 내용 |
|---|---|---|---|
| NF101 | UX | 사용 편의성 | 로딩 스켈레톤·빈 상태·오류 토스트 통일, 입력 즉시 검증, 해요체 안내 문구 |
| NF102 | UI | 가용성(반응형) | 375px ~ 데스크톱, 플래너는 모바일에서 지도 + 하단 시트, 키보드 조작 |
| NF103 | 효율성 | 응답성 | 라우트 단위 코드 분할, 검색 디바운스, 페이징·인덱스, 외부 API 캐시(날씨 30분·충전소 5분), 이미지 lazy-loading |
| NF104 | 효율성 | 정확성 | 공공데이터 원본 사용, 외부 API 실패 시 잘못된 값 대신 안내(502 + 위젯별 독립 로딩), 키 없을 때 "샘플 데이터" 표시 |
| NF105 | 보안 | 계정·데이터 보호 | SHA-256 해시, 세션 ID 재발급, **서비스 계층 권한 검사**, 업로드 검증(확장자+MIME+매직 바이트+5MB+UUID), XSS 방지(`v-html` 0건), API 키는 서버 환경변수만 |
| NF106 | 안정성 | 외부 API 장애 대응 | 키 없이도 기동·전 화면 동작, 크롤링은 별도 스레드·중복 실행 방지, LLM 실패 시 규칙·템플릿 폴백 |

---

## 3. 아키텍처

```mermaid
flowchart LR
  U[브라우저] --> SPA[Vue 3 SPA<br/>frontend/dist]
  SPA -->|axios /api/**| C[RestController]
  C --> S[Service<br/>권한·검증]
  S --> M[MyBatis Mapper] --> DB[(MySQL ssafy_trip)]
  S --> X[외부 API<br/>날씨·충전소·관광공사 사진]
  NC[NewsCrawler 스케줄러] --> DB
  C --> AI[AI 여행 도우미<br/>TravelAssistant · Planner]
  AI -->|Tool| S
  AI -->|ChatClient| L[SSAFY GMS LLM]
```

- **서버** : `RestController → Service(Impl) → Mapper(XML) → MySQL`. 화면은 서버가 그리지 않고, 모든 데이터는 REST API(JSON)로 오갑니다. 실패 응답은 `{ "message": "..." }` 로 통일됩니다.
- **화면** : 빌드한 `frontend/dist` 를 Spring 이 정적 리소스로 서빙하고, 화면 주소(`/attractions`, `/qna/3` …)는 `SpaForwardController` 가 `index.html` 로, 관리자 화면 주소(`/admin`, `/admin/**`)는 `admin.html` 로 넘깁니다 (같은 `dist` 안의 별도 빌드 엔트리 — 사용자 번들에는 관리자 코드가 없습니다). 개발 중에는 Vite(5173)가 `/api`·`/uploads`·`/sample` 을 8080 으로 프록시하고, `/admin/...` 주소는 `admin.html` 로 돌려 줍니다 (관리자 화면은 http://localhost:5173/admin/login) — 같은 출처라 CORS 설정이 필요 없습니다.
- **인증** : 세션 쿠키(HttpOnly). Vue 는 첫 진입에 `/api/auth/me` 로 로그인 상태를 확인하고 라우터 가드로 화면을 막으며, API 는 인터셉터와 서비스가 최종 판단합니다.

### 회차별 변화

| 항목 | 6회차 (DB PJT) | 7회차 (Spring) | 11회차 (Vue) | 12회차 (Spring AI) |
|---|---|---|---|---|
| 서버 | Servlet + JSP, JDBC DAO | **Spring Boot + MyBatis**, Bean 주입 | QnA API 추가 | `ai/` 패키지 추가, 기존 Service 재사용 |
| 화면 | JSP 서버 렌더링 | Thymeleaf 틀 + Vanilla JS(fetch) | **Vue 3 SPA**, 템플릿·페이지 컨트롤러 제거 | AI 도우미 화면 |
| 요청 처리 | `action` 분기 FrontController | `@RestController` + REST | 화면 주소 → `SpaForwardController` | `/api/ai/**` |
| 인증·인가 | `LoginFilter` | `HandlerInterceptor` + `@LoginMember` | 라우터 가드(화면) + 인터셉터(API) | ToolContext 로 세션 아이디 전달 |
| 예외 | 서블릿마다 try-catch | `@RestControllerAdvice` | axios 인터셉터 → 토스트 | Tool 실패는 결과로, LLM 실패는 502/폴백 |

---

## 4. 프로젝트 구조

```
(저장소 루트)                           ← 이 README
├─ frontend/                            ← Vue 3 SPA (npm)
│  ├─ index.html (사용자) · admin.html (관리자) · vite.config.js (멀티 페이지) · package.json
│  ├─ src/
│  │  ├─ main.js · App.vue · router/index.js (라우트 31개 + 404)
│  │  ├─ views/        home · attraction · plan · hotplace · board · notice · qna · news · charger · member · ai
│  │  ├─ components/   layout(AppHeader·AppFooter) · common(PagerNav·ConfirmModal·ToastHost·PostForm…) · attraction(위젯) · plan · board
│  │  ├─ stores/       auth · toast · confirm · planPicker (Pinia)
│  │  ├─ admin/        관리자 앱 (main.js · App.vue · router.js · stores · api · layout · views) — 사용자 번들에 들어가지 않음
│  │  ├─ api/          http.js(axios) + 도메인별 함수 — 화면은 URL 을 직접 쓰지 않음
│  │  ├─ composables/  useLeafletMap · useSortable · useListQuery · useDebounce · usePopIn
│  │  ├─ utils/        format · constants · geo · mapIcons · plan · validate · apiError
│  │  └─ assets/css/   tokens.css · app.css · home.css (포스트카드 디자인)
│  └─ tests/           format · PagerNav · router-guard · admin-guard · plan (Vitest)
└─ spring-project/                      ← Spring Boot 애플리케이션 (Maven)
   ├─ mvnw · mvnw.cmd · pom.xml · .env.example
   ├─ docs/            계획서·결과·API·DB 문서, 클래스 다이어그램·ERD, diagrams/*.mmd, screenshots/, mockups/
   └─ src/main
      ├─ java/com/ssafy/bu0305
      │  ├─ SpringProjectApplication   (실행 클래스)
      │  ├─ config      WebConfig, LoginInterceptor, AdminInterceptor, EnjoyTripProperties, RestClientConfig
      │  ├─ auth        @LoginMember · @LoginAdmin, 각 ArgumentResolver
      │  ├─ controller  SpaForwardController  └─ api  *RestController (REST)
      │  ├─ exception   ApiException, ApiExceptionHandler, UploadExceptionHandler, ExternalApiException
      │  ├─ external    EvChargerClient, NewsCrawler, TourPhotoClient
      │  ├─ model       dto · mapper(@Mapper) · service(인터페이스 + Impl)
      │  ├─ ai          agent · chat · client · config · dto · itinerary · planner · prompt · resource · tool  (12회차 + 6단계)
      │  └─ util        PasswordUtil, TtlCache, GeoUtil, SunTimeCalculator, SidoZcode
      └─ resources
         ├─ application.properties   ├─ mappers/*Mapper.xml   ├─ sql/00 ~ 20
         ├─ prompts/*.st (AI 프롬프트)  ├─ sample/ev-sample.json
         └─ static/sample/hotplaces   (샘플 핫플 사진 — 화면 자체는 frontend/dist 에서 서빙)
```

---

## 5. 클래스 다이어그램

Mermaid 원본은 [`docs/diagrams/`](spring-project/docs/diagrams/) 에 있습니다. 아래 세 그림은 7회차 서버 구조이고, 11·12회차에 추가된 QnA·AI 는 그 아래 Mermaid 다이어그램으로 보충합니다.

**여행 (계획 · 핫플레이스 · 관광지 · 사진)**
![여행](spring-project/docs/class_diagram_travel.png)

**회원 · 커뮤니티 · 관리자**
![회원·커뮤니티](spring-project/docs/class_diagram_community.png)

**외부 연동 · 공통 (날씨 · 일출일몰 · 충전소 · 뉴스 · 업로드 · 캐시)**
![외부 연동](spring-project/docs/class_diagram_external.png)

**QnA 게시판 (11회차)**

```mermaid
classDiagram
  class QnaRestController {
    +list(QnaSearch, Member) PageResponse
    +detail(id, Member, HttpSession) QnaQuestion
    +write(QnaForm, Member)
    +modify(id, QnaForm, Member)
    +remove(id, Member)
    +addAnswer(id, QnaAnswerForm, Member)
    +modifyAnswer(answerId, QnaAnswerForm, Member)
    +removeAnswer(answerId, Member)
  }
  class QnaService {
    <<interface>>
    +list(QnaSearch, Member) PageResponse
    +get(qnaId, Member, countHit) QnaQuestion
    +write(Member, QnaForm) int
    +modify(Member, qnaId, QnaForm)
    +remove(Member, qnaId)
    +addAnswer(Member, qnaId, QnaAnswerForm) int
    +modifyAnswer(Member, answerId, QnaAnswerForm)
    +removeAnswer(Member, answerId)
  }
  class QnaServiceImpl
  class QnaMapper {
    <<MyBatis>>
    +search(QnaSearch) List
    +count(QnaSearch) int
    +findById(qnaId) QnaQuestion
    +insert(q) int
    +update(q) int
    +delete(qnaId) int
    +increaseHit(qnaId) int
    +findAnswers(qnaId) List
    +insertAnswer(a) int
    +updateAnswer(a) int
    +deleteAnswer(answerId) int
  }
  class QnaQuestion {
    qnaId
    userId
    title
    content
    Boolean isSecret
    hit
    answerCount
    status
  }
  class QnaAnswer {
    answerId
    qnaId
    userId
    content
  }
  QnaRestController --> QnaService
  QnaService <|.. QnaServiceImpl
  QnaServiceImpl --> QnaMapper
  QnaMapper ..> QnaQuestion
  QnaQuestion "1" o-- "*" QnaAnswer
```

**AI 여행 도우미 (12회차)**

```mermaid
classDiagram
  class AiRestController {
    +chat(AiChatRequest) AiChatResponse
    +tools() List
    +status() Map
  }
  class TravelAssistant {
    <<Client>>
    +chat(AiChatRequest, Member) AiChatResponse
  }
  class ChatClient {
    <<Spring AI>>
  }
  class IntentAnalyzer
  class RuleBasedIntentAnalyzer
  class ToolPlanner {
    +plan(TravelIntent, loggedIn) ExecutionPlan
  }
  class PlanExecutor {
    +execute(ExecutionPlan, ExecutionContext)
  }
  class AnswerComposer
  class ToolRegistry
  class Tools {
    <<Tool>>
    MemberTool
    AttractionTool
    WeatherTool
    EvChargerTool
    NewsTool
  }
  class ToolResources {
    <<Resource>>
    +toPromptJson() String
  }
  class ExistingServices {
    <<model.service>>
    AttractionService
    WeatherService
    EvChargerService
    NewsService
    MemberService
    PlanService
  }
  AiRestController --> TravelAssistant
  TravelAssistant --> ChatClient : single / agent
  TravelAssistant --> IntentAnalyzer : planner
  IntentAnalyzer --> RuleBasedIntentAnalyzer : 키 없음·실패 시
  TravelAssistant --> ToolPlanner
  TravelAssistant --> PlanExecutor
  TravelAssistant --> AnswerComposer
  PlanExecutor --> Tools
  ToolRegistry --> Tools
  PlanExecutor --> ToolResources
  AnswerComposer --> ChatClient : tools 없이 1회
  Tools --> ExistingServices
```

---

## 6. REST API 요약

전체 요청·응답 예시는 [`docs/API.md`](spring-project/docs/API.md). 실패 응답은 모두 `{ "message": "..." }` 입니다. 🔒 로그인 · 🔐 관리자

| 영역 | 주요 엔드포인트 |
|---|---|
| 관광지 | `GET /api/attractions`, `/{no}`, `/random`, `/{no}/photos`, `/{no}/nearby` |
| 지역·유형 | `GET /api/regions/sidos`, `/sidos/{sidoCode}/guguns`, `GET /api/content-types` |
| 날씨·일출일몰 | `GET /api/weather?lat&lng`, `GET /api/sun?lat&lng&date` |
| 충전소 | `GET /api/ev-chargers?lat&lng&radiusKm` |
| 여행 계획 | `GET /api/plans/me` 🔒 · `/public` · `/{id}`, `POST/PUT/DELETE /api/plans[/{id}]` 🔒, `POST /api/plans/{id}/items` 🔒 |
| 핫플레이스 | `GET/POST(multipart)/PUT/DELETE /api/hotplaces[/{id}]`, `/{id}/nearby`, `POST/DELETE /{id}/like` 🔒 |
| 게시판·공지 | `/api/boards` (+ `/{id}/comments`, `DELETE /api/comments/{id}`), `/api/notices` (쓰기 🔐) |
| **QnA** | `GET /api/qna`, `/{id}`, `POST/PUT/DELETE /api/qna[/{id}]` 🔒, `POST /api/qna/{id}/answers` 🔐, `PUT/DELETE /api/qna/answers/{answerId}` 🔐 |
| 뉴스 | `GET /api/news`, `POST /api/admin/news/crawl` 🔐 |
| 회원 | `POST /api/members`, `/exists`, `/me` 🔒 (`GET/PUT/DELETE`, `/me/stats`), `/find-id`, `/find-pw`, `/api/auth/login·logout·me` |
| 관리자 | `GET /api/admin/stats`, `POST/PUT/DELETE /api/admin/attractions[/{no}]`, `POST /api/admin/attractions/image` 🔐 |
| 여행방 | `GET/POST /api/rooms` 🔒, `GET/PATCH/DELETE /api/rooms/{id}` 🔒, `GET/POST /api/rooms/join/{token}` 🔒, `/api/rooms/{id}/messages·date-window·my-dates·trip-dates·budget·wishes·tasks` 🔒 · 실시간 `/ws` (STOMP) |
| **AI** | `POST /api/ai/chat/stream` (SSE), `GET /api/ai/conversations[/{id}]` 🔒, `DELETE /api/ai/conversations/{id}` 🔒, `GET /api/ai/drafts/{id}`, `POST /api/ai/drafts/{id}/plan` 🔒 · 관리·시연용 `POST /api/ai/chat`, `GET /api/ai/tools`, `GET /api/ai/status` |
| 조회수 | 상세 API 가 자동으로 셈, `POST /api/views/{boards\|notices\|qna\|hotplaces\|plans}/{id}/engaged` (10초 이상 읽음), 목록 `sort=views` |

서버가 살아 있는지 확인하려면 브라우저로 http://localhost:8080/api/regions/sidos 를 열어 시·도 목록 JSON 이 나오는지 보면 됩니다.

---

## 7. DB

제공된 `ssafy_trip` 스키마(sidos · guguns · contenttypes · attractions)에 회원·게시판·공지·여행 계획·핫플·뉴스·QnA 테이블을 추가했습니다. 컬럼·제약·탈퇴 정책은 [`docs/DB.md`](spring-project/docs/DB.md).

![ERD](spring-project/docs/ssafy_trip_erd.png)

위 ERD 는 7회차 기준입니다. 11회차에 추가한 QnA 테이블은 다음과 같습니다.

```mermaid
erDiagram
  members ||--o{ qna_questions : "작성"
  qna_questions ||--o{ qna_answers : "답변"
  members ||--o{ qna_answers : "관리자 작성"
  qna_questions {
    int qna_id PK
    varchar user_id FK
    varchar title
    text content
    tinyint is_secret
    int hit
    datetime created_at
    datetime updated_at
  }
  qna_answers {
    int answer_id PK
    int qna_id FK
    varchar user_id FK
    text content
    datetime created_at
    datetime updated_at
  }
```

SQL 스크립트 순서와 내용은 [0.3](#03-db-만들기) 의 표와 같습니다 (`spring-project/src/main/resources/sql/00` ~ `20`).

---

## 8. 주요 기능 상세

### 8.1 QnA 게시판 (F115)

| 항목 | 정책 |
|---|---|
| 질문 작성 | 로그인 회원. 제목 1~100자, 내용 1~3000자, 비밀 여부 |
| 질문 수정 | 작성자만, **답변이 달리기 전까지만** (이후 409 "답변이 달린 질문은 수정할 수 없어요.") |
| 질문 삭제 | 작성자 또는 관리자 (답변도 함께 삭제 — FK CASCADE) |
| 답변 | **관리자만** 등록·수정·삭제. 질문 하나에 여러 답변 허용 |
| 상태 | 답변 수 > 0 이면 `ANSWERED`, 아니면 `WAITING` (조회 시 계산, 컬럼 없음) |
| 비밀 질문 | 목록에서는 제목을 "비밀 질문이에요"로 가림, 상세는 작성자·관리자만 (그 외 403 → 화면은 안내 후 목록으로) |
| 검색 | `key`(title / content / writer) · `word` · `status` · 페이징, 조회수는 세션당 1회 |

검색 컬럼은 MyBatis `<choose>` 화이트리스트로만 고르고(`${}` 미사용), 비밀글·권한 판정은 모두 서비스에서 합니다. 목록 조건은 주소(`?page=&key=&word=&status=`)와 동기화돼서 새로고침·뒤로가기를 해도 검색 상태가 유지됩니다.

### 8.2 여행 계획 에디터 (F104)

- 왼쪽 Day 열에서 장소를 **드래그해 순서를 바꾸거나 다른 Day 로 옮기면** 번호 핀·Day 색 경로선·이동거리·경비 합계가 즉시 다시 계산됩니다.
- 관광지 검색 패널에서 찾은 곳을 Day 에 추가하고, 관광지 상세에서는 "계획에 담기"로 내 계획을 골라 마지막 Day 끝에 붙입니다.
- 1024px 이하에서는 지도 전체 + 하단 시트(손잡이로 펼침)로 바뀝니다.
- Vue 에서는 SortableJS 가 옮긴 DOM 을 원위치로 되돌린 뒤 데이터 배열을 재정렬해서, 화면은 항상 Vue 가 다시 그립니다 (`useSortable`, `utils/plan.js` — 단위 테스트 있음).

### 8.3 조회수 — 유튜브식 2단계 집계

- **공개 조회수(`hit`)** : 상세 내용이 실제로 응답될 때 1 증가 (비밀 질문·비공개 계획을 403 으로 막으면 세지 않음).
- **중복 제거** : 같은 시청자(로그인 회원 ID, 비로그인은 세션) + 같은 글 + 같은 30분 구간은 1회. `view_logs` 의 UNIQUE 키 + `INSERT IGNORE` 라 탭을 여러 개 동시에 열어도 1회.
- **사람이 아닌 요청 제외** : 봇·크롤러·스크립트 User-Agent, 브라우저 미리 가져오기, 홈 미리보기·수정 폼처럼 "보기"가 아닌 읽기(`X-No-View` 헤더).
- **참여 조회수(`engaged_hit`)** : 화면이 보이는 상태로 10초 이상 머물면 프런트(`useEngagedView`)가 알림 → 조회 기록당 1회. 목록의 **많이 본 순** 은 참여 조회 → 공개 조회 → 최신 순.
- 작성자 본인 조회도 셉니다. 조회 기록은 7일 보관 후 매일 04:10 삭제. 설계 근거는 YouTube 고객센터의 조회수 집계 설명(재생 시작 = 조회, 참여 조회 분리, 품질 낮은 재생 제외)입니다.

### 8.4 AI 여행 도우미 (12회차)

자연어 질문을 받아 **관광지·날씨·전기차 충전소·여행 뉴스·내 정보**를 Tool 로 조회하고, **조회한 자료로만** 답합니다 (`/ai`, 헤더 "AI 도우미"). 자료에 없는 것은 "제공된 자료로는 알 수 없어요"라고 답합니다.

| 모드 | 호출 순서를 정하는 쪽 | LLM 호출 | 키 |
|---|---|---|---|
| 단일 Tool | LLM (고른 Tool 클래스 1개만 노출) | 1 + Tool 라운드 | 필요 |
| AI 자동(다중) | LLM (등록된 Tool 전부 노출 — 현재 9클래스·11메서드, 연쇄 호출) | 1 + Tool 라운드 | 필요 |
| **플래너(서버 주도)** | 서버 `ToolPlanner` — 앞 결과(지역·좌표·번호)를 다음 Tool 입력으로 전달, LLM 은 의도 분석·답변에만 | 고정 2 | 없어도 동작 (규칙 분석 + 템플릿 답변) |

| 구분 | 번호 | 내용 |
|---|---|---|
| 기본 | F1201 | Client / Tool / Service / Resource / Prompt / Config / Planner 역할 분리 |
| 기본 | F1202 | Spring AI 연동, 벤더 비종속 (`springframework.ai.openai` import 0건, 키 없이 기동) |
| 기본 | F1203 | 단일 Tool : 5클래스·7메서드가 기존 Service 에만 위임 (12회차 기준, 현재 9클래스·11메서드) |
| 기본 | F1204 | 다중 Tool : 관광지 검색 → 좌표 → 날씨·충전소·주변 장소 연쇄, 회원 관심지역 → 검색 |
| 기본 | F1205 | Tool 결과(JSON)만 근거로 답변, 근거 없으면 "알 수 없어요", 서버 주도 실행 |
| 심화 | F1206 | Planner : 순서·의존성·불필요 호출 건너뜀(로그인 필요·장소 없음)·최대 호출 수 |
| 심화 | F1207~F1209 | 단일/다중 비교, Spring AI 장단점, AI Server(MCP) 분리 설계 → [`AI_REPORT.md`](spring-project/docs/AI_REPORT.md) |

명세 패키지 ↔ 실제 패키지

| 명세 | 실제 |
|---|---|
| controller | `controller/api/AiRestController`, `controller/api/AiChatRestController` (6단계 대화·SSE), `ai/client/TravelAssistant` (Client 역할) |
| tool | `ai/tool` (Tool 9클래스·11메서드 + `ToolRegistry`; 12회차 때는 5클래스) |
| service · dao | 기존 `model/service` · `model/mapper` 그대로 재사용 |
| config · prompt | `ai/config`, `ai/prompt` + `resources/prompts/*.st`, `application.properties` 의 `spring.ai.*` · `enjoytrip.ai.*` |
| planner · resource | `ai/planner`, `ai/resource` (Tool 결과·실행 기록) |

실측 (S3 "부산 해운대 근처 관광지랑 이번 주 날씨, 전기차 충전소 알려줘", 1회 측정 — [`AI_REPORT.md`](spring-project/docs/AI_REPORT.md))

| 모드 | Tool 호출 | 응답 시간 | 비고 |
|---|---|---|---|
| planner (키 없음) | 4 | 696ms | 템플릿이 Tool 결과를 그대로 나열 |
| planner (키 있음) | 4 | 4,712ms | 날짜별 예보·충전소를 Tool 결과로 정리 |
| agent | 3 (주변 장소 생략) | 7,359ms | 요약 수치가 planner 와 다름 |

6단계 **AI 도우미 2.0** : 대화 에이전트(Tool 11개)가 일정 요청이면 일정 초안(날짜별 코스·날씨·근거 있는 피할 곳/추천)을 만들고, 진행 단계와 답변을 SSE 로 보냅니다 (`POST /api/ai/chat/stream`). 로그인 회원의 대화는 `09_ai_chat.sql` 테이블에 보관·목록·삭제되고, 비회원 대화는 로그인 시 옮겨집니다. 위 3가지 모드(`/api/ai/chat`)는 관리·시연용으로 남아 있습니다. 명세는 [`API.md`](spring-project/docs/API.md) · [`DB.md`](spring-project/docs/DB.md).

안전장치 : 회원 Tool 은 세션의 로그인 아이디만 쓰고(LLM 이 아이디를 넘기는 파라미터 없음) 이메일·비밀번호는 응답에 없음 · 조회 전용 Tool · 질문 500자 · 세션당 분당 10회 · Planner 최대 Tool 6회 · 자료 안의 지시는 따르지 않도록 시스템 프롬프트로 고정 · 답변은 텍스트로만 출력.

---

## 9. 실행 상세

[0장](#0-빠르게-실행하기-quick-start) 의 보충입니다.

### 9.1 macOS · Linux 에서 DB 구축

```bash
cd spring-project/src/main/resources/sql
mysql -uroot -p --default-character-set=utf8mb4 < 00_create_user.sql
for f in 01_schema 02_dump 03_enjoytrip 04_features 05_sample_data 06_qna 07_view_count 08_admin 09_ai_chat 10_plan_regions 11_plan_transits 12_leg_choice 13_trip_room 14_plan_uid 15_room_proposals 16_day_plan 17_custom_places; do
  mysql -ussafy -pssafy --default-character-set=utf8mb4 < "$f.sql" || { echo "실패: $f"; break; }
done
cd -
```

화면 빌드는 같고, 서버 실행만 `./mvnw spring-boot:run` 입니다.

### 9.2 화면 개발 모드 (선택)

화면을 고치면서 바로 보고 싶을 때만 씁니다. 서버(8080)를 켜 둔 채로 **다른 터미널**에서 실행하면 수정 즉시 반영됩니다 → http://localhost:5173

```powershell
cd frontend
npm run dev
```

Vite 가 `/api` · `/uploads` · `/sample` 요청과 여행방 실시간 연결 `/ws`(WebSocket) 를 8080 으로 넘겨 줍니다. 서버가 읽는 빌드 폴더는 `application.properties` 의 `spring.web.resources.static-locations` (`classpath:/static/` + `file:${FRONTEND_DIST:../frontend/dist/}`) 이며, 작업 폴더가 `spring-project/` 가 아닌 곳에서 서버를 띄우면 `FRONTEND_DIST` 로 경로를 지정합니다.

### 9.3 환경변수 (모두 선택)

[`spring-project/.env.example`](spring-project/.env.example) 을 같은 폴더에 `.env` 로 복사해 값을 채우면 서버가 시작할 때 읽습니다 (`spring.config.import=optional:file:.env[.properties]` — 작업 폴더가 `spring-project/` 일 때). 값에 따옴표는 붙이지 않고, 같은 이름의 OS 환경변수·STS *Run Configuration → Environment* 가 있으면 그쪽이 우선합니다. 키는 저장소에 올리지 않습니다(`.env` 는 Git 제외). 프론트에는 키가 하나도 없습니다.

```powershell
cd spring-project
Copy-Item .env.example .env   # 메모장 등으로 열어 키 입력 후 서버 재시작
```

| 변수 | 용도 · 발급 | 없을 때 |
|---|---|---|
| `OPENWEATHER_KEY` | 날씨 (OpenWeatherMap 5일 예보) — openweathermap.org 가입 후 *My API keys* (활성화까지 최대 2시간) | 날씨 위젯에 "API 키 설정 후 볼 수 있어요" 안내 |
| `DATA_GO_KR_KEY` | 충전소·관광공사 사진·**교통편 시간표** — data.go.kr 에서 *한국환경공단 전기자동차 충전소 정보(15076352)*, *한국관광공사 국문 관광정보(15101578)*, *국토교통부_(TAGO) 열차정보(15098552)·고속버스정보(15098522)·시외버스정보(15098541)·국내항공운항정보(15098526)* 활용신청 후 마이페이지의 **일반 인증키** | 충전소는 `sample/ev-sample.json` 샘플("샘플 데이터" 표시), 사진은 기본 사진만, 교통편은 시간표 없이 수단·역 이름만 저장 |
| `KAKAO_REST_KEY` | 길 최적화 — developers.kakao.com *내 애플리케이션 → 앱 키 → REST API 키* (카카오맵 사용 설정). 자동차(카카오모빌리티)·대중교통·도보(카카오맵) 경로 | 이동 시간·경로선은 직선거리 기반 **추정값**("약" 표시), 순서 최적화는 그대로 동작 |
| `GMS_API_KEY` | AI 여행 도우미의 LLM (SSAFY GMS) | `/ai` 는 플래너 규칙 모드만, 단일·AI 자동 모드는 키 안내 |
| `AI_CHAT_MODEL` · `AI_REASONING_EFFORT` · `AI_BASE_URL` | GMS 모델명(기본 `gpt-6-luna`) · 추론 강도(기본 `none`, 거부되면 `low`) · GMS 주소 | 기본값 |
| `ENJOYTRIP_MOCK=true` | 시연용 : 키가 없어도 샘플 날씨 5일 표시 | 안내 문구 |
| `ENJOYTRIP_NEWS_AUTO_CRAWL` | 시작 시 뉴스가 0건이면 1회 수집 (오프라인이면 `false`) | `true` |
| `FRONTEND_DIST` | 서버가 서빙할 Vue 빌드 폴더 | `../frontend/dist/` |
| `UPLOAD_DIR` | 업로드 사진 폴더 (Git 제외) | `./uploads` |
| `DB_USERNAME` · `DB_PASSWORD` | DB 계정 | `ssafy` / `ssafy` |

PowerShell 에서는 같은 창에서 변수를 넣고 바로 실행합니다 (창을 닫으면 사라집니다).

```powershell
$env:GMS_API_KEY="발급받은 키"; $env:OPENWEATHER_KEY="발급받은 키"
cd spring-project
.\mvnw spring-boot:run
```

### 9.4 테스트

```powershell
cd spring-project
.\mvnw test          # 백엔드 (0.3 의 DB 가 있어야 함, 테스트 데이터는 롤백)
cd ..\frontend
npm test             # 프론트 (Vitest, DB·서버 불필요)
```

| 구분 | 결과 (2026-12-07) | 범위 |
|---|---|---|
| 백엔드 | **615개 통과** | 단위(일출·일몰 계산·TTL 캐시·날씨 요약·뉴스 파싱·충전소 묶기·**시청자 판정**) · **조회수**(중복 제거·봇 제외·참여 1회·403 이면 안 셈·정렬) · 서비스(Mockito : 게시판·공지·계획·핫플·**QnA** 권한/검증) · 매퍼·컨트롤러(`@SpringBootTest`, 로컬 MySQL, 테스트 후 롤백) · **AI 54개**(Tool·Tool 정의·의도 분석·Planner·실행기·답변 템플릿·API) · **길 최적화**(지역 블록·경로·교통편 시간표·직접 고른 위치·출발지·귀가지·개인정보 가림) · **여행방**(방·초대·계획안 편집·투표, 화면과 같은 op 공통 케이스 `room-ops/cases.json`) |
| 프론트 | **222개 통과** · 테스트 파일 29개 (Node 22.19 이상에서 `npm test`) | 날짜·금액 유틸, `PagerNav`, 라우터 가드(비로그인), **관리자 라우터 가드·로그인 저장소**, 계획 유틸(드래그 재정렬·기간 변경·저장 본문), 참여 조회 타이머(`useEngagedView`), 편집 op(`planOps` 공통 케이스), 일정·시간표 계산, 경로·교통편, Day 최적화, 직접 고른 위치, 출발지·귀가지, 여행방 소켓·계획안 편집 |

### 9.5 테스트 계정

| 구분 | 아이디 / 비밀번호 | 만드는 스크립트 |
|---|---|---|
| 일반 회원 | `ssafy / ssafy` | `03_enjoytrip.sql` |
| 일반 회원 | `traveler1 / traveler1234`, `seaview / seaview1234` | `05_sample_data.sql` |
| 관리자 | `04_features.sql` 의 초기 관리자 계정 (`/admin/login` 으로만 로그인) | `04_features.sql` |

### 9.6 문제 해결

| 증상 (로그·화면) | 원인 | 해결 |
|---|---|---|
| 서버 시작 시 `Communications link failure` / `Connection refused` | MySQL 이 꺼져 있음 | MySQL 서비스 시작 (Windows : 서비스 `MySQL80`) 후 다시 실행 |
| `Access denied for user 'ssafy'@'localhost'` | DB 계정 없음·비밀번호 다름 | `00_create_user.sql` 을 root 로 실행하거나, 내 계정으로 `$env:DB_USERNAME`·`$env:DB_PASSWORD` 지정 |
| `Unknown database 'ssafy_trip'` | `01_schema.sql` 미실행 | [0.3](#03-db-만들기) 순서대로 실행 |
| 화면에 오류 토스트, 로그에 `Table 'ssafy_trip.xxx' doesn't exist` | `03`~`13` 중 빠진 스크립트 | 빠진 스크립트 실행 (QnA 만 안 되면 `06_qna.sql`) |
| 로그에 `Unknown column 'engaged_hit'` / `view_logs doesn't exist` | 예전 DB 에 `07_view_count.sql` 미실행 | `07_view_count.sql` 한 번 실행 (두 번 실행하면 `Duplicate column` 오류 — 이미 적용된 것) |
| 관리자 로그인 실패 | `04_features.sql` 미실행, 또는 사용자 로그인 화면(`/members/login`)에서 시도 | `04` 실행 후 `/admin/login` 으로 로그인 (관리자 계정은 사용자 사이트에서 로그인되지 않는다) |
| 관리 기록·대시보드 오류, `admin_logs doesn't exist` | 예전 DB 에 `08_admin.sql` 미실행 | `08_admin.sql` 한 번 실행 |
| 로그에 `Unknown column 'day_starts'` | 예전 DB 에 `16_day_plan.sql` 미실행 | `16_day_plan.sql` 한 번 실행 |
| 로그에 `Unknown column 'uid'` / `Field 'uid' doesn't have a default value` | 예전 DB 에 `14_plan_uid.sql` 미실행 | `14_plan_uid.sql` 한 번 실행 |
| 여행방 화면 오류, `trip_rooms doesn't exist` | 예전 DB 에 `13_trip_room.sql` 미실행 | `13_trip_room.sql` 한 번 실행 |
| 로그에 `Unknown column 'leg_choice'` | 예전 DB 에 `12_leg_choice.sql` 미실행 | `12_leg_choice.sql` 한 번 실행 |
| 로그에 `plan_transits doesn't exist` | 예전 DB 에 `11_plan_transits.sql` 미실행 | `11_plan_transits.sql` 한 번 실행 |
| 로그에 `Unknown column 'default_mode'` / `plan_regions doesn't exist` | 예전 DB 에 `10_plan_regions.sql` 미실행 | `10_plan_regions.sql` 한 번 실행 (기존 계획은 그대로 열리고, 저장하면 지역 블록으로 저장됨) |
| 한글이 `???` 나 깨진 글자로 보임 | 스크립트를 utf8mb4 가 아닌 문자셋으로 넣음 | `DROP DATABASE ssafy_trip;` 후 `--default-character-set=utf8mb4` 로 `01` 부터 다시 |
| `01_schema.sql` 재실행 시 외래 키 오류 | 다른 테이블이 관광지를 참조 중 | `DROP DATABASE ssafy_trip;` 후 `01` 부터 다시 |
| http://localhost:8080 이 404 / 빈 화면 | `frontend/dist` 없음, 또는 서버 작업 폴더가 `spring-project/` 가 아님 | [0.4](#04-화면-빌드) 빌드 후 재시작, 다른 폴더에서 띄웠다면 `FRONTEND_DIST` 지정 |
| 화면을 고쳤는데 8080 에 반영 안 됨 | 8080 은 빌드 결과만 서빙 | `npm run build` 다시, 또는 개발 모드(5173) 사용 |
| `Port 8080 was already in use` | 다른 프로그램이 8080 사용 | 그 프로그램 종료 (확인 : `Get-NetTCPConnection -LocalPort 8080`) |
| `release version 21 not supported` / `invalid target release: 21` | JDK 가 21 미만 | JDK 21 설치 후 `JAVA_HOME` 지정 |
| `mvnw` 를 찾을 수 없음 | 폴더 위치 / 셸 차이 | `spring-project` 폴더에서 PowerShell 은 `.\mvnw`, cmd 는 `mvnw.cmd`, macOS·Linux 는 `./mvnw` |
| `npm run build` 가 Node 버전 오류로 실패 | Node 20.19 미만 | Node 22 LTS 설치 |
| 시작 로그에 뉴스 수집 경고 | 인터넷이 막힌 환경 | 무시해도 됨, 또는 `$env:ENJOYTRIP_NEWS_AUTO_CRAWL="false"` |
| 날씨에 "API 키 설정 후 볼 수 있어요" | 정상 (키 없음) | 키를 넣거나 시연용 `$env:ENJOYTRIP_MOCK="true"` |

---

## 10. 실행 화면

모든 캡처는 `npm run build` 후 `:8080` 단독 실행에서 1280px 폭(모바일 1장은 375px)으로 찍은 Vue 화면입니다. (7회차 Thymeleaf 화면 캡처는 [`docs/screenshots/`](spring-project/docs/screenshots/) 의 `01`~`22` 에 남겨 두었습니다.)

| 메인 | 관광지 찾기 (부산 · 숙박) |
|---|---|
| ![메인](spring-project/docs/screenshots/vue_01_main.jpg) | ![관광지 찾기](spring-project/docs/screenshots/vue_02_attraction_list.jpg) |

| 관광지 상세 (날씨 · 일출일몰 · 사진 · 근처 탭) | 여행 계획 에디터 |
|---|---|
| ![관광지 상세](spring-project/docs/screenshots/vue_03_attraction_detail.jpg) | ![계획 에디터](spring-project/docs/screenshots/vue_04_plan_editor.jpg) |

| 핫플 등록 | 자유게시판 | 공지사항 |
|---|---|---|
| ![핫플 등록](spring-project/docs/screenshots/vue_05_hotplace_form.jpg) | ![자유게시판](spring-project/docs/screenshots/vue_06_board.jpg) | ![공지](spring-project/docs/screenshots/vue_07_notice.jpg) |

**QnA (F115)**

| 목록 (상태 탭 · 검색 · 비밀글 🔒) | 상세 + 관리자 답변 |
|---|---|
| ![QnA 목록](spring-project/docs/screenshots/vue_08_qna_list.jpg) | ![QnA 상세](spring-project/docs/screenshots/vue_09_qna_detail_answer.jpg) |

| 비밀 질문 접근 (타인 → 안내 후 목록) | 질문 작성 (비밀 체크) |
|---|---|
| ![비밀 질문](spring-project/docs/screenshots/vue_10_qna_secret.jpg) | ![질문 작성](spring-project/docs/screenshots/vue_11_qna_form.jpg) |

| 여행 뉴스 | 충전소 (샘플 데이터) |
|---|---|
| ![뉴스](spring-project/docs/screenshots/vue_12_news.jpg) | ![충전소](spring-project/docs/screenshots/vue_13_chargers.jpg) |

| 로그인 | 회원가입 | 내 정보 |
|---|---|---|
| ![로그인](spring-project/docs/screenshots/vue_14_login.jpg) | ![회원가입](spring-project/docs/screenshots/vue_15_join.jpg) | ![내 정보](spring-project/docs/screenshots/vue_16_mypage.jpg) |

| 관리자 | AI 도우미 (플래너 모드) | 모바일 (375px) |
|---|---|---|
| ![관리자](spring-project/docs/screenshots/vue_17_admin.jpg) | ![AI](spring-project/docs/screenshots/vue_18_ai.jpg) | ![모바일](spring-project/docs/screenshots/vue_19_mobile.jpg) |

---

## 11. 디자인 — "포스트카드"

여행 엽서·티켓·폴라로이드를 모티프로 한 디자인 시스템입니다. 시안은 [`docs/mockups/`](spring-project/docs/mockups/index.html), 실제 스타일은 `frontend/src/assets/css/` (`tokens.css` 디자인 토큰 + `app.css` + `home.css`) 입니다.
크림 바탕에 점 패턴, 2px 잉크 테두리 + 오프셋 그림자, 코랄·머스타드 포인트, Black Han Sans(제목) · Gaegu(손글씨) · Pretendard(본문). 기울어진 엽서 카드·탑승권·스크랩북은 `rotate`, 등장 모션은 `translate` 로 분리해 호버와 충돌하지 않고, `prefers-reduced-motion` 에서는 모션을 끕니다. Vue 로 옮길 때 클래스 이름을 그대로 유지해서 7회차와 같은 화면이 나옵니다.

---

## 12. 구현하며 신경 쓴 점

**서버**
- **권한은 서비스 계층에서** : 화면의 버튼 숨김·라우터 가드와 별개로, 타인 글·계획·핫플·QnA 를 API 로 직접 호출하면 403. 관리자 전용은 `AdminInterceptor` + 서비스 이중 확인.
- **업로드 보안** : 확장자·Content-Type·**매직 바이트**·5MB·UUID 파일명·경로 이탈 차단, 프로젝트 밖 폴더 저장, DB 성공 후에만 이전 파일 삭제, 탈퇴 시 사진 정리.
- **SQL 인젝션 방지** : 값은 모두 `#{}`, 검색 대상·정렬은 `<choose>` 분기로만 SQL 에 반영, LIKE 와일드카드 이스케이프.
- **외부 API 는 서버가 프록시** : 키를 클라이언트에 노출하지 않고, 캐시(`TtlCache`)·타임아웃·502 변환·위젯별 독립 로딩. 일출·일몰은 외부 API 없이 계산(천문연 발표값과 ±2분 이내를 테스트로 검증).
- **뉴스 크롤링** : RSS 공개 피드만, 요청 간 1초, 본문은 저장하지 않고 원문 링크로 이동, `link_hash` UNIQUE + `INSERT IGNORE`, 시작 시 수집은 별도 스레드.
- **데이터 함정** : `guguns.gugun_code` 는 시도마다 반복 → 항상 `(sido_code, gugun_code)` 로 조인. Lombok 원시 `boolean isPublic` 은 JSON 키가 `public` 이 되므로 래퍼 `Boolean` 으로 통일(QnA `isSecret` 도 같음).

**화면 (Vue)**
- **세션 로그인 유지** : JWT 대신 기존 세션 쿠키. 로그인 상태는 Pinia 메모리에만 두고(`localStorage` 에는 "아이디 저장" 을 고른 경우의 아이디 문자열만), 로그인 후 `redirect` 는 내부 경로만 허용해 오픈 리다이렉트를 막습니다.
- **XSS** : 게시글·댓글·QnA·뉴스·AI 답변은 `{{ }}` 텍스트 바인딩만 쓰고 `v-html` 은 0건. 관광지 소개 같은 외부 HTML 은 `DOMParser` 로 텍스트만 뽑고, 지도 팝업은 DOM 노드에 `textContent` 로 만듭니다.
- **지도·드래그 수명주기** : Leaflet 객체는 `ref` 로 감싸지 않고(프록시 오동작 방지) 언마운트 때 `map.remove()`, 마커는 레이어 그룹 하나를 교체합니다.
- **쿼리 동기화** : 목록 화면의 검색 조건을 주소와 맞춰 새로고침·뒤로가기·링크 공유가 됩니다 (`useListQuery`).
- **SPA 서빙** : 페이지 컨트롤러 9개·템플릿·Thymeleaf 의존성을 지우고 `SpaForwardController` 하나로 화면 주소를 넘깁니다. 인터셉터는 API 만(JSON 401/403) 보호합니다.

**AI**
- **서버 주도 실행** : Planner 모드에서 LLM 은 Tool 을 직접 부르지 않고, 서버가 정한 순서로 실행한 결과(JSON)만 받아 답합니다. 그래서 호출 수가 고정이고 키가 없어도 같은 Tool 체인이 돕니다.
- **기존 자산 재사용** : Tool 은 기존 Service 를 감싸기만 해서, 세 모드가 같은 Tool 빈을 공유하고 AI 때문에 새 Mapper 를 만들지 않았습니다.

---

## 13. 알려진 한계

- **경로 거리는 직선거리(하버사인)** 합계입니다. 실제 도로 경로·소요시간은 지원하지 않습니다 (확장 : OSRM / 카카오 모빌리티).
- 날씨는 OpenWeatherMap 무료 5일 예보라 **5일 이내**의 날짜만 표시합니다. 충전소 실시간 데이터는 `DATA_GO_KR_KEY` 가 있을 때만 실제 값입니다.
- 지도는 명세에 나온 지도 API 대신 키가 필요 없는 Leaflet + OpenStreetMap 을 썼습니다 (지도 호출부가 `useLeafletMap` 한곳에 모여 있어 교체가 쉽습니다).
- 플래너의 **터치 드래그**와 모바일 하단 시트 펼침은 실기기로 확인하지 못했습니다. 사진 업로드는 입력 요소에 파일을 넣어 확인했고 실제 파일 선택 창으로는 눌러 보지 않았습니다.
- 프론트 단위 테스트는 유틸·`PagerNav`·라우터 가드·계획 유틸에 한정되고, 목록·상세·폼 화면은 브라우저에서 직접 확인했습니다.
- AI 실측은 시나리오별 1회 측정이며 LLM 호출 수는 세지 않았습니다. agent 모드는 같은 질문에서도 Tool 을 생략하거나 수치를 다르게 요약할 수 있습니다. 키 없는 규칙 분석은 키워드 기반이라 "강릉"에서 강원도를 추론하지 못하는 식으로 표현을 놓칠 수 있습니다. 쓰기 Tool·RAG·대화 메모리는 범위 밖입니다.
- 실행 화면 캡처는 날씨·AI 키 없이 찍었습니다 (날씨 안내 문구, AI 플래너 규칙 모드).
- 5장의 PNG 클래스 다이어그램과 7장의 ERD 이미지는 7회차 기준이라 QnA·AI 가 없습니다 (Mermaid 다이어그램으로 보충).

---

## 14. 문서 목록

| 문서 | 내용 |
|---|---|
| [`docs/API.md`](spring-project/docs/API.md) | REST API 전체 명세 (요청·응답·권한) |
| [`docs/DB.md`](spring-project/docs/DB.md) | 테이블·제약·인덱스·탈퇴 정책 |
| [`docs/DEV_PLAN.md`](spring-project/docs/DEV_PLAN.md) · [`docs/IMPLEMENTATION_GUIDE.md`](spring-project/docs/IMPLEMENTATION_GUIDE.md) | 7회차 개발 계획·구현 가이드 |
| [`docs/VUE_DEV_PLAN.md`](spring-project/docs/VUE_DEV_PLAN.md) | 11회차 Vue 전환·QnA 개발 계획 |
| [`docs/SPRING_AI_DEV_PLAN.md`](spring-project/docs/SPRING_AI_DEV_PLAN.md) | 12회차 Spring AI 개발 계획 |
| [`docs/AI_RESULTS.md`](spring-project/docs/AI_RESULTS.md) | Spring AI 기능별 실행·검증 결과 |
| [`docs/AI_REPORT.md`](spring-project/docs/AI_REPORT.md) | 고찰 보고서 (단일/다중 Tool 비교, 장단점, AI Server 분리 설계) |
| [`docs/diagrams/`](spring-project/docs/diagrams/) · [`docs/mockups/`](spring-project/docs/mockups/index.html) | 다이어그램 원본(Mermaid) · 디자인 시안 |
