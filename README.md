# 뭐하지 — 친구와 함께 짜는 여행 계획

공공 관광데이터로 국내 여행지를 찾고, 날짜별 일정과 동선을 짜는 웹 서비스입니다. 빈 계획이나 AI 초안으로 시작하거나, 친구를 여행방에 초대해 함께 일정을 확정할 수 있습니다.

**[체험판 열기](https://mohaji-demo.alswnstl23.workers.dev)** · 설치나 가입 없이 화면을 써 볼 수 있습니다. 서버 대신 브라우저에 담긴 예시 자료로 움직이고, 입력한 내용은 그 브라우저에만 남습니다. AI 답변도 준비된 예시입니다. 체험판용 코드는 이 저장소에 넣지 않았습니다.

![뭐하지 홈](spring-project/docs/screenshots/final/01-home.jpg)

홈은 ‘여행을 담는 캐리어’를 주제로 구성했습니다. 캐리어가 펼쳐지면 뭉치가 탄 차가 출발하고 제주·부산·서울·경주 배경이 차례로 바뀝니다. 노란 잠금쇠 버튼으로 계획을 시작하며, 아래쪽에서 가방 모양 계획 카드와 지역 짐표를 볼 수 있습니다.

## 한눈에 보기

| 기능 | 할 수 있는 일 |
| --- | --- |
| 계획 시작·편집 | 홈에서 지역·날짜를 골라 시작합니다. 편집기에서 날짜별 장소, 방문 시각, 비용, 교통편을 조정하고 저장한 계획을 공유하거나 캘린더로 내보냅니다. |
| AI 여행 도우미 | 대화나 조건 양식으로 일정 초안을 요청합니다. 날짜마다 다른 도시를 말하면 도시 간 이동편까지 담습니다. 날짜별 코스와 추천 근거를 확인한 뒤 개인 계획으로 저장해 편집할 수 있습니다. |
| 친구와 여행방 | 친구를 초대해 날짜와 찜한 장소를 모으고, 계획안을 실시간으로 공동 편집합니다. 투표로 의견을 모은 뒤 방장이나 공동 방장이 일정을 확정하면 각자 개인 계획으로 가져갈 수 있습니다. |
| 여행 취향 테스트 | 질문에 답해 내 여행 취향을 확인하고, 여행방에서 멤버의 취향을 모아 장소 추천을 봅니다. |
| 여행지 찾기 | 지역·유형·이름으로 관광지를 검색하고, 지도에서 위치와 주변 장소를 살펴봅니다. 상세 화면에서 사진·영업시간·예보·후기를 확인할 수 있습니다. |
| 커뮤니티 | 핫플과 여행 후기를 공유하고, 자유게시판에서 댓글을 달거나 QnA에 질문을 남깁니다. |
| 관리자 | 공지·관광지·콘텐츠를 관리하고, QnA에 답변하거나 브리핑을 수동으로 발행합니다. |
| 매일 아침 브리핑 | 매일 한국 시각 06:00에 여행 뉴스를 수집하고, 지역별 요약과 원문 링크를 담은 PDF를 발행합니다. |

## 실행 화면

| 화면 | 화면 |
| --- | --- |
| ![홈](spring-project/docs/screenshots/final/01-home.jpg)<br>**홈** · 펼친 캐리어의 계획 시작 폼과 취향 게임·AI에게 묻기·친구와 여행방 포켓 카드 | ![여행지 찾기](spring-project/docs/screenshots/final/s05-attractions.jpg)<br>**여행지 찾기** · 조건을 바꾸며 목록과 지도를 함께 탐색 |
| ![계획 편집기](spring-project/docs/screenshots/final/s02-plan-editor.jpg)<br>**계획 편집기** · 작은 캐리어로 묶은 날짜별 장소와 방문 순서 조정 | ![계획 보기](spring-project/docs/screenshots/final/s02-plan-view.jpg)<br>**계획 보기** · 저장한 일정과 동선 확인 |
| ![AI 도우미 시작](spring-project/docs/screenshots/final/s03-ai-start.jpg)<br>**AI 도우미 시작** · 대화 또는 양식으로 여행 조건 입력 | ![AI 일정 초안](spring-project/docs/screenshots/final/s03-ai-draft.jpg)<br>**AI 일정 초안** · 날짜별 코스와 추천 이유 검토 |
| ![도시 간 교통편](spring-project/docs/screenshots/final/s14-transit.jpg)<br>**도시 간 교통편** · 열차·버스·항공 시간표를 비교해 일정에 반영 | ![추천 계획](spring-project/docs/screenshots/final/s17-home-plans.jpg)<br>**추천 계획** · 운영자 추천과 좋아요 많은 계획을 끌어서 넘겨 보기 |
| ![여행방 한눈에](spring-project/docs/screenshots/final/s04-room.jpg)<br>**여행방 한눈에** · 현재 단계와 다음 할 일 확인 | ![여행방 찜](spring-project/docs/screenshots/final/05-room-wishes.jpg)<br>**여행방 찜** · 장소를 찾아 담고 10개씩 모아 보기 |
| ![계획안 투표](spring-project/docs/screenshots/final/s04b-room-proposals.jpg)<br>**계획안 투표** · 후보 일정 비교와 투표 | ![계획안 확정](spring-project/docs/screenshots/final/s09-room-confirm.jpg)<br>**계획안 확정** · 최종 일정 확인과 확정 |
| ![취향 맞춤 추천](spring-project/docs/screenshots/final/s15-room-taste.jpg)<br>**취향 맞춤 추천** · 멤버 취향을 모아 장소와 이유 추천 | ![지출·정산](spring-project/docs/screenshots/final/s16-room-expenses.jpg)<br>**지출·정산** · 부담 금액과 송금할 사람 계산 |
| ![비로그인 초대](spring-project/docs/screenshots/final/s08-room-invite-guest.jpg)<br>**비로그인 초대** · 방을 미리 보고 로그인 뒤 입장 | ![커뮤니티](spring-project/docs/screenshots/final/s06-community.jpg)<br>**커뮤니티** · 게시글 검색과 여행 후기 탐색 |
| ![관리자](spring-project/docs/screenshots/final/s07-admin.jpg)<br>**관리자** · 운영 현황과 관리 메뉴 | ![브리핑 PDF](spring-project/docs/screenshots/final/s10-briefing-pdf.jpg)<br>**브리핑 PDF** · 지역별 이슈와 기사 원문 링크 |

## 빠르게 실행하기

### 1. 준비물

- **JDK 21**. 저장소에 Maven Wrapper가 포함돼 있습니다.
- **MySQL 8.x**. 기본 접속 주소는 `localhost:3306`입니다.
- **Node.js 22.22.2 이상(22.x)**, **24.15.0 이상(24.x)** 또는 **26 이상**. `package.json`에 직접 지정한 Node 버전은 없으며, 이 범위는 잠금 파일의 Vite·Vitest·jsdom 요구 사항을 함께 충족합니다.

### 2. DB 만들기

[SQL 스크립트 폴더](spring-project/src/main/resources/sql)에서 `00`부터 `40`까지 번호순으로 한 번씩 실행합니다. 관광지 전체 자료(`02_dump.sql`, 약 5만 건)는 용량과 배포 조건 때문에 공개 저장소에 넣지 않았고, 같은 형식의 샘플을 넣었습니다. MySQL Workbench에서 관리자 계정으로 접속하고 **File → Run SQL Script…**에서 문자셋을 `utf8mb4`로 지정합니다. `00`은 로컬 개발용 DB 계정을 준비하고, `01`은 `ssafy_trip` 스키마를 만듭니다. `02`부터는 실행 창의 기본 스키마를 `ssafy_trip`으로 지정합니다. `36`까지 적용한 DB는 시연 데이터가 필요할 때 `37`만 실행하면 됩니다. `37`까지 적용한 DB는 `38`~`40`을 차례로 실행하면 됩니다.

| 파일 | 내용 |
| --- | --- |
| `00_create_user.sql` | 로컬 개발용 DB 계정과 권한 |
| `01_schema.sql` | 스키마, 지역·유형·관광지 테이블 |
| `02_sample.sql` | 공공 관광데이터 샘플. 지역 전체와 대표 관광지 2,513곳 |
| `03_enjoytrip.sql` | 회원 테이블, 검색 인덱스, 테스트 회원 |
| `04_features.sql` | 관리자 시드, 게시판·계획·핫플·뉴스 |
| `05_sample_data.sql` | 샘플 회원과 콘텐츠 |
| `06_qna.sql` | QnA 질문·답변 |
| `07_view_count.sql` | 콘텐츠 조회 기록 |
| `08_admin.sql` | 관리자 활동 기록 |
| `09_ai_chat.sql` | AI 대화·메시지·일정 초안 |
| `10_plan_regions.sql` | 계획의 지역 블록 |
| `11_plan_transits.sql` | 지역 간 교통편, 시각·체류 시간 |
| `12_leg_choice.sql` | 구간별 경로 선택 |
| `13_trip_room.sql` | 여행방과 멤버·날짜·찜·대화·할 일 |
| `14_plan_uid.sql` | 지역 블록과 장소의 고유 ID |
| `15_room_proposals.sql` | 계획안 공동 편집·투표·개인 사본 |
| `16_day_plan.sql` | 날짜별 출발 시각 |
| `17_custom_places.sql` | 직접 고른 위치 저장 |
| `18_plan_endpoints.sql` | 계획의 출발지·귀가지 |
| `19_friends.sql` | 친구 요청과 관계 |
| `20_taste.sql` | 여행 취향 테스트 결과 |
| `21_return_leg.sql` | 귀가 구간 이동수단과 경로 |
| `22_plan_likes_popular.sql` | 계획 좋아요·운영자 추천·인기 지역 |
| `23_room_manager.sql` | 공동 방장과 권한 요청 |
| `24_route_cache.sql` | 경로 조회 캐시 |
| `25_plan_checklist.sql` | 개인 계획 준비물 체크리스트 |
| `26_room_expenses.sql` | 방 지출과 정산 |
| `27_wishes_and_bookmarks.sql` | 여행방 찜 확장과 개인 찜 폴더 |
| `28_notifications.sql` | 인앱 알림 |
| `29_attraction_hours.sql` | 관광지 영업시간 캐시 |
| `30_notice_guest_plan.sql` | 비로그인 계획 작성 안내 |
| `31_rebrand_mohaji.sql` | 공지의 서비스 이름 갱신 |
| `32_expense_receipt.sql` | 지출의 영수증 사진 경로 |
| `33_attraction_geo_idx.sql` | 지도 범위 검색 인덱스 |
| `34_board_places.sql` | 게시글의 장소 태그와 별점 |
| `35_community_more.sql` | 커뮤니티 샘플 데이터 보강 |
| `36_batch_briefing.sql` | Spring Batch 메타데이터와 브리핑 테이블 |
| `37_sample_more.sql` | 공개 여행 계획, 커뮤니티·찜·취향·인기 지역, 여행방 시연 데이터 |
| `38_plan_cost_extras.sql` | 여행 계획 경비에 시내 교통비·주차비 추정값 컬럼 추가 |
| `39_privacy.sql` | 여행방에서 시작한 AI 대화에 방 번호를 남겨 멤버 권한 확인 |
| `40_plan_private_stays.sql` | 남의 공개 계획을 복사할 때 숙소 위치 없이 저장 |

### 3. 환경 설정

저장소 루트에서 [`.env.example`](spring-project/.env.example)을 복사합니다. `spring-project`를 작업 폴더로 실행하면 Spring이 `spring.config.import=optional:file:.env[.properties]` 설정으로 이 파일을 읽습니다. 다른 DB 계정을 쓰는 경우 `DB_USERNAME`과 `DB_PASSWORD`를 지정합니다.

```powershell
Copy-Item spring-project/.env.example spring-project/.env
```

| 변수 | 사용처 | 비워 둔 경우 |
| --- | --- | --- |
| `GMS_API_KEY` | SSAFY GMS 대화·일정 초안·추천·영수증 읽기·브리핑 요약 | AI 대화 화면에서 직접 검색·계획 작성을 안내합니다. 규칙 기반 Planner API는 조회 결과를 반환하고, 브리핑은 기사 제목 목록을 사용합니다. |
| `KAKAO_REST_KEY` | 자동차·대중교통·도보 경로, 카카오 장소 검색과 좌표→주소 변환 | 거리 기반 추정 경로와 이동시간을 표시합니다. 카카오 장소·주소 조회는 키를 설정해야 사용할 수 있습니다. |
| `DATA_GO_KR_KEY` | 공공데이터포털 충전소, 관광지 추가 사진·영업정보, TAGO 운행편 | 충전소는 샘플, 사진은 DB 대표 사진 등을 표시합니다. 외부 영업정보·운행편 조회는 제한되며 교통편은 직접 입력할 수 있습니다. |
| `OPENWEATHER_KEY` | OpenWeatherMap의 좌표별 최대 5일 예보 | 예보 대신 안내를 표시합니다. `ENJOYTRIP_MOCK=true`를 설정하면 예시 날씨를 표시합니다. |

### 4. 화면 빌드와 서버 실행

저장소 루트에서 실행합니다.

```powershell
cd frontend
npm ci
npm run build
cd ../spring-project
.\mvnw.cmd spring-boot:run
```

macOS·Linux에서는 마지막 명령을 `./mvnw spring-boot:run`으로 실행합니다. Spring 서버가 `../frontend/dist/`를 서빙하며, 브라우저에서 `http://localhost:8080`에 접속합니다. 화면을 개발할 때는 서버를 띄운 상태에서 `frontend/`의 `npm run dev`로 `http://localhost:5173`을 엽니다.

### 5. 테스트 계정

| 구분 | 아이디 / 비밀번호 | 만드는 스크립트 |
|---|---|---|
| 일반 회원 | `ssafy / ssafy` | `03_enjoytrip.sql` |
| 일반 회원 | `traveler1 / traveler1234`, `seaview / seaview1234` | `05_sample_data.sql` |
| 관리자 | `04_features.sql` 의 초기 관리자 계정 (`/admin/login` 으로만 로그인) | `04_features.sql` |

## 기술 스택

| 영역 | 기술 |
| --- | --- |
| 백엔드 | Java 21, Spring Boot 4.1.2, Spring MVC, Spring WebSocket(STOMP) |
| 데이터 | MySQL 8.x, MySQL Connector/J 9.7.0, MyBatis Spring Boot Starter 4.0.0 |
| AI·배치 | Spring AI 2.0.2, SSAFY GMS, Spring Batch 6.0.6(JDBC), Jsoup 1.18.3, OpenHTMLtoPDF(PDFBox) 1.2.4 |
| 프런트엔드 | Vue 3.5.46, Vite 8.3.8, Vue Router 5.5.1, Pinia 4.1.0, Axios 1.21.1 |
| 지도·편집 | Leaflet 1.9.4, OpenStreetMap, SortableJS 1.15.7 |
| 테스트 | JUnit, Mockito, Vitest 5.1.2, Vue Test Utils 2.6.0, jsdom 31.0.1 |

## 아키텍처와 ERD

![시스템 아키텍처](spring-project/docs/images/architecture.png)

- 사용자·관리자 Vue 앱은 Spring MVC의 REST API를 호출하며 서버는 세션으로 로그인과 권한을 확인합니다.
- Spring AI는 서버가 모은 관광지 후보와 기사 근거를 바탕으로 초안을 만들고, 진행 상태와 결과를 SSE로 전달합니다.
- 여행방의 편집 요청은 권한과 계획안 버전을 확인한 뒤 저장합니다. 저장이 끝나면 STOMP로 방 멤버에게 변경을 전달합니다.
- MyBatis와 MySQL로 업무 데이터를 관리합니다. Spring Batch는 RSS 기사 스냅샷과 지역별 요약을 저장하고 PDF를 발행합니다.

![ERD 전체 개요](spring-project/docs/images/erd_overview.png)

영역별 ERD · [회원·커뮤니티](spring-project/docs/images/erd_member_community.png) · [관광지·여행계획](spring-project/docs/images/erd_attraction_plan.png) · [친구 여행방](spring-project/docs/images/erd_room.png) · [AI·배치 브리핑](spring-project/docs/images/erd_ai_batch.png)

## 프로젝트 구조

```text
.
├── frontend/
│   ├── src/
│   │   ├── views/                    사용자 화면
│   │   ├── admin/                    관리자 앱
│   │   ├── components/               공용·기능별 UI
│   │   ├── composables/              지도·소켓·목록 등 공통 동작
│   │   └── api/ · router/ · stores/  API 요청·라우팅·상태
│   └── tests/                        프런트엔드 테스트
└── spring-project/
    ├── src/
    │   ├── main/
    │   │   ├── java/com/ssafy/bu0305/
    │   │   │   ├── controller/ · auth/ · config/       REST·인증·설정
    │   │   │   ├── model/ · external/                  모델·서비스·외부 연동
    │   │   │   ├── ai/ · batch/                        AI 도우미·브리핑
    │   │   │   ├── room/ · friend/ · taste/            여행방·친구·취향
    │   │   │   └── bookmark/ · notification/          찜·알림
    │   │   └── resources/
    │   │       ├── mappers/ · sql/                    MyBatis 매퍼·DB 스크립트
    │   │       └── prompts/                           AI 프롬프트
    │   └── test/                                      백엔드 테스트
    └── docs/                                          명세·설계·최종 산출물
```

## REST API 요약

| 영역 | 대표 경로 |
| --- | --- |
| 회원·세션 | `POST /api/members`, `POST /api/auth/login`, `GET /api/members/me` |
| 관광지·날씨·이동 | `GET /api/attractions`, `GET /api/weather`, `POST /api/routes/legs`, `GET /api/transit/timetable` |
| 여행 계획·찜 | `POST /api/plans`, `GET /api/plans/{id}`, `GET /api/bookmarks/folders` |
| AI 도우미 | `POST /api/ai/chat/stream` (SSE), `POST /api/ai/drafts/{id}/plan` |
| 여행방·초대 | `POST /api/rooms`, `GET /api/rooms/join/{token}` (미리보기), `POST /api/rooms/join/{token}` (입장) |
| 계획안 공동 편집·투표 | `POST /api/rooms/{id}/proposals/{pid}/ops`, `PUT /api/rooms/{id}/vote`, `POST /api/rooms/{id}/confirm` |
| 친구 | `GET /api/friends`, `POST /api/friends/requests`, `POST /api/friends/requests/{userId}/accept` |
| 여행 취향 | `GET /api/taste/questions`, `PUT /api/taste/me`, `GET /api/rooms/{id}/taste/recommendations` |
| 알림 | `GET /api/notifications`, `PATCH /api/notifications/{id}/read` |
| 커뮤니티 | `GET /api/boards`, `POST /api/boards/{id}/comments`, `GET /api/qna` |
| 관리자·브리핑 | `GET /api/admin/stats`, `GET /api/admin/briefings`, `POST /api/admin/briefings/run`, `GET /api/admin/briefings/{briefingId}/pdf` |

## 테스트

| 대상 | 실행 위치 | 명령 | 규모 |
| --- | --- | --- | --- |
| 백엔드 | `spring-project/` | `.\mvnw.cmd test` (Windows), `./mvnw test` (macOS·Linux) | 1,422건 실행, 실패 0건, 건너뜀 3건 (2026-12-23) |
| 프런트엔드 | `frontend/` | `npm ci` 후 `npm test` | 77개 파일, 605건 통과 (2026-12-24) |

백엔드 통합 테스트에는 `00`~`40`을 적용한 MySQL 테스트 DB가 필요합니다. 기본 DB 대신 테스트 DB를 사용하려면 환경변수 `SPRING_DATASOURCE_URL`로 JDBC URL을 지정합니다.

## 문서 목록

| 문서 | 내용 |
| --- | --- |
| [서버 배포](deploy/README.md) | Docker Compose 구성, 설치·백업·복원 |
| [REST API 명세](spring-project/docs/API.md) · [DB 명세](spring-project/docs/DB.md) | 요청·응답, 권한, 테이블 제약과 인덱스 |
| [프로젝트 기획 명세](spring-project/docs/planning/PROJECT_SPEC.md) · [계획안 공동 편집](spring-project/docs/ROOM_PLAN_OPS.md) · [브리핑 배치](spring-project/docs/batch/README.md) | 기능 설계와 구현 흐름 |
| [요구사항 정의서](spring-project/docs/design/requirements.md) · [유스케이스 다이어그램](spring-project/docs/images/usecase.png) | 기능 범위와 인수 기준 |
| [활용 데이터](spring-project/docs/design/datasets.md) · [AI 기능 설명](spring-project/docs/AI_REPORT.md) | 데이터 출처와 이용 조건, AI 처리 흐름 |

## 팀

2026년 11월 13일부터 12월 24일까지 두 명이 함께 만들었습니다. [Lee-MJ01](https://github.com/Lee-MJ01)(팀장)과 팀원 1명이 참여했습니다.
