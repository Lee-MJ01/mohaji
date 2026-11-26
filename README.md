# EnjoyTrip – Web Spring 관통 프로젝트 (7회차)

공공데이터(한국관광공사 국문 관광정보)를 활용한 **지역 관광지 탐색 · 여행 계획 서비스**입니다.
6회차(DB PJT)의 EnjoyTrip 을 **Spring Boot + MyBatis + REST API** 구조로 바꾸고, 명세서의 필수·추가·심화·기타 기능(F101~F114)과 관리자 Usecase 까지 모두 구현했습니다. 화면은 여행 엽서를 모티프로 한 **"포스트카드" 디자인**으로 새로 만들었습니다.

- 구현 범위 : 명세서 **전체 기능** (F101 ~ F114 + 관리자 관광지 등록)
- 실행 주소 : http://localhost:8080
- **12회차 Spring AI 특화 모듈** : "AI 여행 도우미"(`/ai`) — 관광지·날씨·충전소·뉴스·내 정보를 Tool 로 조회해 **조회한 자료로만** 답합니다. 단일 Tool / AI 자동(다중) / **서버 주도 Planner** 3모드, GMS 키가 없어도 Planner 규칙 모드로 동작합니다. → [13장](#13-spring-ai--ai-여행-도우미-12회차) · [`docs/AI_RESULTS.md`](spring-project/docs/AI_RESULTS.md) · [`docs/AI_REPORT.md`](spring-project/docs/AI_REPORT.md) · [`docs/SPRING_AI_DEV_PLAN.md`](spring-project/docs/SPRING_AI_DEV_PLAN.md)
- **11회차 Web Vuejs PJT** : 프론트엔드를 **Vue 3 SPA(Vite)** 로 전환하고, 새 필수 기능 **QnA 게시판(F115)** 을 추가했습니다. 개발 중에는 `localhost:5173`, 빌드 후에는 `:8080` 하나로 동작합니다. → [14장](#14-vue-spa-전환-11회차) · [`docs/VUE_DEV_PLAN.md`](spring-project/docs/VUE_DEV_PLAN.md)
- 문서 : [`docs/API.md`](spring-project/docs/API.md) · [`docs/DB.md`](spring-project/docs/DB.md) · 개발 계획 [`docs/DEV_PLAN.md`](spring-project/docs/DEV_PLAN.md) · 구현 가이드 [`docs/IMPLEMENTATION_GUIDE.md`](spring-project/docs/IMPLEMENTATION_GUIDE.md) · 디자인 시안 [`docs/mockups/`](spring-project/docs/mockups/index.html)

![메인](spring-project/docs/screenshots/01_main.jpg)

---

## 1. 기술 스택

| 구분 | 사용 기술 |
|---|---|
| Back-End | Java 21, Spring Boot 4.1.2 (Spring MVC), MyBatis (mybatis-spring-boot-starter 4.0.0), Lombok, Bean Validation |
| View | **Vue 3 SPA** (Vite · Vue Router · Pinia · axios) — 11회차에 Thymeleaf + Vanilla JS 에서 전환, 자세한 내용은 [14장](#14-vue-spa-전환-11회차) |
| DB | MySQL 8.x (`ssafy_trip`, 계정 `ssafy` / `ssafy`) |
| 지도 | Leaflet 1.9 + OpenStreetMap (키 불필요) |
| 드래그앤드롭 | SortableJS 1.15 (여행 계획 에디터, 모바일 터치 지원) |
| 크롤링 | Jsoup 1.18 (Google 뉴스 RSS 파싱) |
| 외부 API | OpenWeatherMap(날씨), 공공데이터포털 한국환경공단 충전소·한국관광공사 사진 — **키가 없어도 모든 화면이 동작** |
| 빌드 / 도구 | Maven (Maven Wrapper 포함), STS 5 |

---

## 2. 개선된 요구사항 목록

### 기능적 요구사항

| 번호 | 분류 | 요구사항명 | 요구사항 상세 | 우선순위 | 구현 |
|---|---|---|---|---|---|
| F101 | 여행 | 지역별 관광지 정보 | 시·도 / 구·군 선택, 카드와 지도 마커 연동, 메인에 시·도별 관광지 수 | 필수 | ✅ |
| F102 | 여행 | 관광지·숙박·음식점 조회 | 콘텐츠 유형 스티커 필터 | 필수 | ✅ |
| F103 | 여행 | 문화시설·공연·여행코스·쇼핑 조회 | 유형 필터 + 이름 검색 + 페이징 | 필수 | ✅ |
| F104 | 여행 | 여행 계획 경로 설정 | Day 별 일정·방문 시각·비용·메모·예산 게이지, 관광지 검색해 지도에 추가, **드래그앤드롭으로 순서·Day 이동**, 번호 핀 + Day 색 경로선 + 직선 이동거리, 공개 공유 링크, 목록·수정·삭제, 관광지에서 "계획에 담기" | 추가 | ✅ |
| F105 | 여행 | 회원 hotplace 등록 | 사진 업로드(검증), 지도 클릭 위치, 다녀온 날·유형·설명, 스크랩북 목록, 좋아요, 인기순 | 추가 | ✅ |
| F106 | 여행 | 관광지 뉴스 크롤링 | Google 뉴스 RSS 를 6시간마다 수집(+관리자 수동 수집), 중복 방지, 지역 필터·검색 | 심화 | ✅ |
| F107 | 회원 | 회원 관리 | 가입(아이디 중복 확인·관심 지역), 조회, 수정, 탈퇴(작성 데이터·사진 정리) | 필수 | ✅ |
| F108 | 회원 | 로그인 관리 | 로그인·로그아웃, 아이디 찾기, 비밀번호 찾기 | 필수 | ✅ |
| F109 | 커뮤니티 | 공지사항 | 관리자 등록·수정·삭제, 상단 고정, 사용자 조회·**검색** | 심화 | ✅ |
| F110 | 커뮤니티 | 공유게시판 | 글 CRUD, 작성자 권한, 검색(제목·내용·작성자), 페이징, 댓글, 조회수 | 심화 | ✅ |
| F111 | 기타 | 관광지 날씨 | 5일 일별 날씨(30분 캐시), 여행 계획 보기에서 여행 기간 날씨 | – | ✅ |
| F112 | 기타 | 관광지 사진 | 대표 사진 + 반경 3km 회원 핫플 사진 + 라이트박스 | – | ✅ |
| F113 | 기타 | 일출·일몰 | 외부 API 없이 계산(NOAA 근사, ±2분), 해 위치 아크 | – | ✅ |
| F114 | 기타 | 전기차 충전소 | 시도·내 위치 기준 충전소 지도·목록, 대기·충전중·점검 상태 핀, 사용 가능만, 5분 캐시 | – | ✅ |
| 관리자 | Usecase | 관광지 등록 | 관리자만 관광지 등록·수정·삭제(계획에 담긴 곳은 삭제 불가), 사진 URL 또는 업로드, 지도 클릭 좌표, 통계 대시보드 | – | ✅ |

### 비기능적 요구사항

| 번호 | 분류 | 요구사항명 | 적용 내용 |
|---|---|---|---|
| NF101 | UX | 사용 편의성 | 모든 화면에 로딩 스켈레톤·빈 상태·오류 토스트를 통일, 입력 즉시 검증, 해요체 안내 문구 |
| NF102 | UI | 가용성(반응형) | 1280 / 1024 / 768 / 390px 확인, 플래너는 모바일에서 지도 + 하단 시트 |
| NF103 | 효율성 | 응답성 | 페이징·인덱스, 외부 API 캐시(날씨 30분·충전소 5분), 이미지 lazy-loading |
| NF104 | 효율성 | 정확성 | 외부 API 실패 시 잘못된 값 대신 안내(502 + 위젯별 독립 로딩), 출처 표기 |
| NF105 | 보안 *(추가)* | 계정·데이터 보호 | SHA-256 해시, 세션 ID 재발급, 서비스 계층 작성자 검사(화면 버튼 숨김만으로 끝내지 않음), `AdminInterceptor`, 업로드 검증(확장자+MIME+매직 바이트+5MB+UUID), XSS 방지(`textContent`/`esc()`), API 키는 서버 환경변수 |
| NF106 | 안정성 *(추가)* | 외부 API 장애 대응 | 키 없이도 기동·전 화면 동작(날씨 안내, 충전소 샘플), 크롤링은 별도 스레드·중복 실행 방지 |

---

## 3. 6회차 대비 변경점

| 항목 | 6회차 (DB PJT) | 7회차 (Spring PJT) |
|---|---|---|
| 프레임워크 | Servlet + JSP | **Spring Boot (Spring MVC)** |
| DB 연동 | JDBC `DBUtil` + DAO | **MyBatis Mapper 인터페이스 + XML** (동적 SQL `<where>`, `<if>`, `<foreach>`) |
| 객체 관리 | 싱글턴 직접 구현 | **Spring Bean + 생성자 주입** |
| 요청 처리 | `action` 분기 FrontController | **`@RestController` + REST API** |
| 화면 | JSP 서버 렌더링 | Thymeleaf 는 화면 틀만, 데이터는 JS 가 REST 로 조회 |
| 인증·인가 | `LoginFilter` | **`HandlerInterceptor`(로그인·관리자) + `@LoginMember` ArgumentResolver** |
| 예외 처리 | 서블릿마다 try-catch | **`@RestControllerAdvice`** 로 `{ "message": ... }` 일관 응답 |

---

## 4. 프로젝트 구조

```
spring-project/                        ← Git 저장소 루트 (이 README)
├─ frontend/                           ← Vue 3 SPA (11회차) — 구조는 14장
└─ spring-project/                     ← Spring Boot 애플리케이션
   ├─ docs/  API.md, DB.md, DEV_PLAN.md, IMPLEMENTATION_GUIDE.md, 클래스 다이어그램·ERD PNG, diagrams/*.mmd, screenshots/, mockups/
   └─ src/main
      ├─ java/com/ssafy/bu0305
      │  ├─ config      WebConfig, LoginInterceptor, AdminInterceptor, EnjoyTripProperties, RestClientConfig
      │  ├─ auth        @LoginMember, LoginMemberArgumentResolver
      │  ├─ controller  SpaForwardController (Vue 화면 주소 → index.html)      └─ api  *RestController (REST)
      │  ├─ exception   ApiException, ApiExceptionHandler, UploadExceptionHandler, ExternalApiException
      │  ├─ external    EvChargerClient, NewsCrawler, TourPhotoClient
      │  ├─ model       dto · mapper(@Mapper) · service(인터페이스 + Impl)
      │  └─ util        PasswordUtil, TtlCache, GeoUtil, SunTimeCalculator, SidoZcode
      └─ resources
         ├─ mappers/    *Mapper.xml        ├─ sql/  00 ~ 06
         ├─ sample/ev-sample.json          └─ static/sample/hotplaces  (화면은 frontend/dist 에서 서빙)
```

요청 흐름 : `브라우저 → Vue SPA(frontend/dist)` + `axios('/api/…') → *RestController → Service(Impl) → Mapper(XML) → MySQL`
(7회차 구조는 `*PageController → Thymeleaf 틀 + fetch` 였고, 11회차에 위 구조로 바꿨습니다.)

---

## 5. 클래스 다이어그램 (Spring & MyBatis)

Mermaid 원본은 [`docs/diagrams/`](spring-project/docs/diagrams/) 에 있습니다.

**여행 (계획 · 핫플레이스 · 관광지 · 사진)**
![여행](spring-project/docs/class_diagram_travel.png)

**회원 · 커뮤니티 · 관리자**
![회원·커뮤니티](spring-project/docs/class_diagram_community.png)

**외부 연동 · 공통 (날씨 · 일출일몰 · 충전소 · 뉴스 · 업로드 · 캐시)**
![외부 연동](spring-project/docs/class_diagram_external.png)

---

## 6. REST API 요약

전체 요청·응답 예시는 [`docs/API.md`](spring-project/docs/API.md). 실패 응답은 모두 `{ "message": "..." }` 입니다. 🔒 로그인 · 🔐 관리자

| 영역 | 주요 엔드포인트 |
|---|---|
| 관광지 | `GET /api/attractions`, `/{no}`, `/random`, `/{no}/photos`, `/{no}/nearby` |
| 날씨·일출일몰 | `GET /api/weather?lat&lng`, `GET /api/sun?lat&lng&date` |
| 충전소 | `GET /api/ev-chargers?lat&lng&radiusKm` |
| 여행 계획 | `GET /api/plans/me` 🔒 · `/public` · `/{id}`, `POST/PUT/DELETE /api/plans[/{id}]` 🔒, `POST /api/plans/{id}/items` 🔒 |
| 핫플레이스 | `GET/POST(multipart)/PUT/DELETE /api/hotplaces[/{id}]`, `POST/DELETE /{id}/like` 🔒 |
| 게시판·공지 | `/api/boards` (+ `/{id}/comments`, `/api/comments/{id}`), `/api/notices` (쓰기 🔐) |
| 뉴스 | `GET /api/news`, `POST /api/admin/news/crawl` 🔐 |
| 회원 | `/api/members`, `/api/members/me` 🔒, `/api/auth/login·logout·me`, `find-id`, `find-pw` |
| 관리자 | `GET /api/admin/stats`, `POST/PUT/DELETE /api/admin/attractions[/{no}]` 🔐 |

---

## 7. DB

제공된 `ssafy_trip` 스키마(sidos · guguns · contenttypes · attractions)에 회원·게시판·공지·여행 계획·핫플·뉴스 테이블을 추가했습니다. 자세한 내용은 [`docs/DB.md`](spring-project/docs/DB.md).

![ERD](spring-project/docs/ssafy_trip_erd.png)

| 파일 (`src/main/resources/sql/`) | 내용 |
|---|---|
| `00_create_user.sql` | (선택) DB 계정 `ssafy` / `ssafy` 생성 |
| `01_schema.sql` · `02_dump.sql` | 제공 스키마 · 데이터 (관광지 50,915건) |
| `03_enjoytrip.sql` | 유형 39 명칭 보정, `members`, 검색 인덱스, 테스트 계정 |
| `04_features.sql` | `members.role` + 관리자 계정, boards · comments · notices · plans · plan_items · hotplaces · hotplace_likes · news |
| `05_sample_data.sql` | 화면 확인용 샘플 (회원, 글·댓글, 공지, 계획, 핫플) |
| `06_qna.sql` | QnA 게시판 (11회차) : `qna_questions` · `qna_answers` + 시연용 샘플 3건 |

---

## 8. 실행 방법

1. **DB 구축** – MySQL 에서 `src/main/resources/sql/` 의 스크립트를 `00`(선택) → `01` → `02` → `03` → `04` → `05` → `06` 순서로 **한 번씩** 실행합니다.
   `02_dump.sql` 은 15MB 라 Workbench 의 *File → Run SQL Script* 나 CLI 를 쓰세요. CLI 예 (한글이 깨지지 않게 `--default-character-set=utf8mb4`):
   ```powershell
   cmd /c "mysql -ussafy -pssafy --default-character-set=utf8mb4 ssafy_trip < spring-project\src\main\resources\sql\04_features.sql"
   ```
2. **프론트 빌드** (Vue) – 처음 한 번, 그리고 화면을 고칠 때마다
   ```powershell
   cd frontend
   npm install
   npm run build
   ```
3. **실행** – STS 에서 `SpringProjectApplication` 실행, 또는 터미널에서
   ```powershell
   cd spring-project
   ./mvnw spring-boot:run
   ```
4. **접속** – http://localhost:8080 (서버가 `frontend/dist` 를 함께 서빙합니다)
   - 화면을 고치며 개발할 때는 서버를 켜 둔 채 `cd frontend; npm run dev` → http://localhost:5173 (`/api` 는 8080 으로 프록시)

### 환경변수 (모두 선택 — 없어도 서버와 모든 화면이 동작)

| 변수 | 용도 | 없을 때 |
|---|---|---|
| `OPENWEATHER_KEY` | 날씨 (OpenWeatherMap 5일 예보) | 날씨 위젯에 "API 키 설정 후 볼 수 있어요" 안내 |
| `DATA_GO_KR_KEY` | 충전소(한국환경공단)·관광공사 사진 — 공공데이터포털 **Encoding** 키 | 충전소는 `sample/ev-sample.json` 샘플 데이터("샘플 데이터" 표시), 사진은 기본 사진만 |
| `ENJOYTRIP_MOCK=true` | 시연용 : 키가 없어도 샘플 날씨 5일 표시 | 안내 문구 |
| `GMS_API_KEY` | AI 여행 도우미의 LLM (SSAFY GMS, OpenAI 호환) | `/ai` 는 Planner 규칙 모드로 조회 결과만 보여 주고, 단일·AI 자동 모드는 키 안내만 |
| `AI_CHAT_MODEL` · `AI_REASONING_EFFORT` · `AI_BASE_URL` | GMS 모델명(기본 `gpt-6-luna`) · 추론 강도(기본 `none`, 거부되면 `low`) · 주소 | 기본값 |
| `UPLOAD_DIR` | 업로드 사진 폴더 (기본 `./uploads`, Git 제외) | `./uploads` |
| `DB_USERNAME` · `DB_PASSWORD` | DB 계정 | `ssafy` / `ssafy` |

### 테스트 계정

| 구분 | 아이디 / 비밀번호 |
|---|---|
| 일반 회원 | `ssafy / ssafy`, `traveler1 / traveler1234`, `seaview / seaview1234` |
| 관리자 | `admin / admin1234` |

### 테스트

```powershell
cd spring-project
./mvnw test          # 백엔드 (로컬 MySQL 필요)
cd ../frontend
npm test             # 프론트 단위 테스트 (Vitest)
```
**백엔드** : 단위(SunTimeCalculator·TtlCache·날씨 요약·뉴스 파싱·충전소 묶기) · 서비스(Mockito: 게시판·공지·계획·핫플·**QnA** 권한/검증) · 매퍼·컨트롤러(`@SpringBootTest`, 로컬 MySQL 필요, 테스트 후 롤백) · AI 합계 125개.
**프론트** : 날짜·금액 유틸, `PagerNav`, 라우터 가드(비로그인·비관리자), 계획 유틸(드래그 재정렬·기간 변경·저장 본문) 25개.

---

## 9. 실행 화면

| 메인 | 관광지 찾기 (부산 · 음식점) |
|---|---|
| ![메인](spring-project/docs/screenshots/01_main.jpg) | ![관광지 찾기](spring-project/docs/screenshots/02_attraction_list.jpg) |

### 관광지 상세 — 갤러리 · 날씨(샘플) · 일출·일몰 · 주변 충전소 · 근처 핫플 · 관련 뉴스 탭 (F111~F114)
![관광지 상세](spring-project/docs/screenshots/03_attraction_detail.jpg)

### 여행 계획 (F104)
| 내 계획 목록 (D-day) | 에디터 — 드래그 전 | 에디터 — 경복궁을 Day 1 → Day 2 로 드래그 |
|---|---|---|
| ![계획 목록](spring-project/docs/screenshots/04_plan_list.jpg) | ![드래그 전](spring-project/docs/screenshots/05_planner_before.jpg) | ![드래그 후](spring-project/docs/screenshots/06_planner_after_drag.jpg) |

드래그하면 번호 핀·Day 색 경로선·이동거리·경비가 즉시 다시 계산됩니다. 1024px 이하에서는 지도 전체 + 하단 시트(손잡이로 펼침)로 바뀝니다.

### 핫플레이스 (F105)
| 스크랩북 목록 | 등록 (드롭존 · 지도 클릭 위치) |
|---|---|
| ![핫플 목록](spring-project/docs/screenshots/07_hotplace_list.jpg) | ![핫플 등록](spring-project/docs/screenshots/08_hotplace_form.jpg) |

### 뉴스 · 충전소 · 관리자
| 여행 뉴스 (F106) | 충전소 (F114) | 관리자 대시보드 |
|---|---|---|
| ![뉴스](spring-project/docs/screenshots/09_news.jpg) | ![충전소](spring-project/docs/screenshots/15_chargers.jpg) | ![관리자](spring-project/docs/screenshots/16_admin.jpg) |

### 커뮤니티 (F109 · F110)
| 공지사항 (고정 공지 강조) | 게시판 목록 |
|---|---|
| ![공지](spring-project/docs/screenshots/10_notice_list.jpg) | ![게시판 목록](spring-project/docs/screenshots/11_board_list.jpg) |

| 게시글 상세 + 댓글 | 글쓰기 | 글 수정 |
|---|---|---|
| ![상세](spring-project/docs/screenshots/12_board_detail.jpg) | ![글쓰기](spring-project/docs/screenshots/13_board_write.jpg) | ![수정](spring-project/docs/screenshots/14_board_edit.jpg) |

### 회원 (F107 · F108)
| 회원가입 | 로그인 | 아이디 찾기 | 비밀번호 찾기 |
|---|---|---|---|
| ![가입](spring-project/docs/screenshots/17_join.jpg) | ![로그인](spring-project/docs/screenshots/18_login.jpg) | ![아이디](spring-project/docs/screenshots/19_find_id.jpg) | ![비밀번호](spring-project/docs/screenshots/20_find_pw.jpg) |

| 내 정보 (계획·핫플·글 수) | 정보 수정 |
|---|---|
| ![내 정보](spring-project/docs/screenshots/21_mypage.jpg) | ![수정](spring-project/docs/screenshots/22_modify.jpg) |

---

## 10. 디자인 — "포스트카드"

여행 엽서·티켓·폴라로이드를 모티프로 한 디자인 시스템입니다 ([`docs/mockups/c-system.css`](spring-project/docs/mockups/c-system.css) → `static/css/tokens.css` + `app.css`).
크림 바탕에 점 패턴, 2px 잉크 테두리 + 오프셋 그림자, 코랄·머스타드 포인트, Black Han Sans(제목) · Gaegu(손글씨) · Pretendard(본문). 기울어진 엽서 카드·탑승권·스크랩북은 `rotate` 속성, 등장 모션은 `translate` 속성으로 분리해 호버와 충돌하지 않고, `prefers-reduced-motion` 에서는 모션을 끕니다. Lighthouse 접근성 : 메인 97 · 관광지 목록 96 · 플래너 100.

---

## 11. 구현하며 신경 쓴 점

- **권한은 서비스 계층에서** : 화면의 수정·삭제 버튼 숨김과 별개로, 타인 글·계획·핫플을 API 로 직접 호출하면 모두 403. 관리자 전용은 `AdminInterceptor` + 서비스 이중 확인.
- **업로드 보안** : 확장자·Content-Type·**매직 바이트**·5MB·UUID 파일명·경로 이탈 차단, 저장은 프로젝트 밖 폴더, DB 성공 후에만 이전 파일 삭제, 회원 탈퇴 시 사진도 정리.
- **JSON 키 함정** : Lombok 원시 `boolean isPublic` 은 JSON 키가 `public` 이 되므로 래퍼 `Boolean isPublic` 로 통일.
- **외부 API 는 서버가 프록시** : 키를 클라이언트에 노출하지 않고, 캐시(`TtlCache`)·타임아웃·502 변환·위젯별 독립 로딩.
- **일출·일몰은 계산** : 외부 API 없이 NOAA 근사식, 천문연 발표값과 ±2분 이내임을 테스트로 검증.
- **뉴스 크롤링** : RSS 공개 피드만 사용, 요청 간 1초, 본문은 저장하지 않고 원문 링크로 이동, `link_hash` UNIQUE + `INSERT IGNORE`, 시작 시 수집은 별도 스레드(기동 지연 없음).
- **구군 코드 중복** : `guguns.gugun_code` 는 시도마다 반복 → 항상 `(sido_code, gugun_code)` 로 조인, `LEFT JOIN`.
- **SQL 인젝션 방지** : 값은 모두 `#{}`, 검색 대상·정렬은 enum/값 분기(`<choose>`)로만 SQL 에 반영, LIKE 와일드카드 이스케이프.
- **XSS 방지** : 사용자 입력은 `textContent` 또는 `esc()` 로만 출력 (게시글 본문 줄바꿈은 CSS `white-space: pre-wrap`).

## 12. 알려진 한계

- **경로 거리는 직선거리(하버사인)** 합계입니다. 실제 도로 경로·소요시간은 지원하지 않습니다 (확장 : OSRM / 카카오 모빌리티).
- 날씨는 OpenWeatherMap 무료 5일 예보라 **5일 이내**의 여행 날짜만 표시합니다. 충전소 실시간 데이터는 `DATA_GO_KR_KEY` 가 있을 때만 실제 값입니다 (응답 구조는 키 발급 후 실데이터로 한 번 더 확인 필요).
- 지도는 명세의 Kakao 대신 키가 필요 없는 Leaflet + OpenStreetMap 을 썼습니다 (지도 호출부가 한곳에 모여 있어 교체가 쉽습니다).
- 플래너의 **터치 드래그**는 SortableJS 터치 설정(길게 눌러 시작)만 적용했고 실기기로는 확인하지 못했습니다 (데스크톱 드래그·모바일 폭 레이아웃은 확인).

---

## 13. Spring AI — AI 여행 도우미 (12회차)

자연어 질문을 받아 **관광지·날씨·전기차 충전소·여행 뉴스·내 정보**를 Tool 로 조회하고, 조회한 자료로만 답하는 기능입니다 (`/ai`, 헤더 "AI 도우미"). 기존 Service 를 그대로 재사용하고 LLM 호출 코드는 `ai/` 패키지에 모았습니다.

- 결과 : [`docs/AI_RESULTS.md`](spring-project/docs/AI_RESULTS.md) · 고찰(F1207~F1209) : [`docs/AI_REPORT.md`](spring-project/docs/AI_REPORT.md) · 계획 : [`docs/SPRING_AI_DEV_PLAN.md`](spring-project/docs/SPRING_AI_DEV_PLAN.md)

### 기술 스택 (추가분)

| 구분 | 사용 기술 |
|---|---|
| AI | Spring AI **2.0.2** (`spring-ai-starter-model-openai`), SSAFY **GMS**(OpenAI 호환) — 코드는 `ChatClient` 인터페이스만 사용 |
| JSON | Jackson 3 (`tools.jackson.databind`, Spring Boot 4 기본) — 명세의 "Jackson-databind" |

### 실행 방법

```powershell
$env:GMS_API_KEY="발급받은 키"   # 없으면 생략 — Planner 규칙 모드로 동작
cd spring-project
./mvnw spring-boot:run
```

http://localhost:8080/ai 에서 모드를 고르고 질문합니다. 키는 환경변수로만 받으며 저장소에 넣지 않습니다(`.env` 는 Git 제외).

### 3가지 모드

| 모드 | 호출 순서를 정하는 쪽 | 키 |
|---|---|---|
| 단일 Tool | LLM (고른 Tool 클래스 1개만 노출) | 필요 |
| AI 자동(다중) | LLM (Tool 5개 전부 노출, 연쇄 호출) | 필요 |
| 플래너(서버 주도) | 서버 `ToolPlanner` (앞 결과를 다음 입력으로 전달, LLM 은 분석·답변에만) | 없어도 동작 |

### 기본 기능 / 심화 기능

| 구분 | 번호 | 내용 |
|---|---|---|
| 기본 | F1201 | Client / Tool / Service / Resource / Prompt / Config / Planner 역할 분리 |
| 기본 | F1202 | Spring AI 연동, 벤더 비종속(`springframework.ai.openai` import 0건) |
| 기본 | F1203 | 단일 Tool : 5클래스·7메서드가 기존 Service 에 위임 |
| 기본 | F1204 | 다중 Tool : 검색 → 좌표 → 날씨·충전소·주변 연쇄 |
| 기본 | F1205 | Tool 결과(JSON)만 근거로 답변, 근거 없으면 "알 수 없어요", 서버 주도 실행 |
| 심화 | F1206 | Planner : 순서·의존성·불필요 호출 건너뜀·최대 호출 수 |
| 심화 | F1207~F1209 | 단일/다중 비교, Spring AI 장단점, AI Server(MCP) 분리 설계 → `docs/AI_REPORT.md` |

### 명세 패키지 ↔ 실제 패키지

| 명세 | 실제 |
|---|---|
| controller | `controller/api/AiRestController`, `controller/AiPageController`, `ai/client/TravelAssistant` |
| tool | `ai/tool` |
| service | 기존 `model/service` (그대로 재사용) |
| dao | 기존 `model/mapper` (그대로 재사용) |
| config | `ai/config`, `application.properties` 의 `spring.ai.*` · `enjoytrip.ai.*` |
| planner | `ai/planner` |

### API

| 메서드 | URL | 설명 |
|---|---|---|
| POST | `/api/ai/chat` | `{message, mode: SINGLE\|AGENT\|PLANNER, tool}` → 답변 + `toolCalls` + `plannedSteps` + `skippedSteps` (400/429/502) |
| GET | `/api/ai/tools` | Tool 목록과 설명 |
| GET | `/api/ai/status` | `{aiAvailable, model}` |

### 안전장치

회원 Tool 은 세션의 로그인 아이디만 쓰고(LLM 파라미터 없음) 이메일·비밀번호는 응답에 없음 · 조회 전용 Tool · 질문 500자 제한 · 세션당 분당 10회 · Planner 최대 Tool 6회 · LLM 답변은 `textContent` 로만 출력.

### 알려진 한계

- LLM 실행 결과(`AI_RESULTS.md` 5장)는 시나리오별 1회 측정이며 LLM 호출 수는 세지 않았습니다. agent 모드는 같은 질문에서 Tool 을 생략하거나 요약 수치가 planner 와 다를 수 있습니다.
- 키 없는 규칙 분석은 키워드 규칙이라 표현이 다르면 놓칠 수 있습니다(예: "강릉"에서 강원도를 추론하지 않음).
- 쓰기 Tool·RAG·대화 메모리는 범위 밖입니다.

---

## 14. Vue SPA 전환 (11회차)

11회차 Web Vuejs PJT : EnjoyTrip 의 **프론트엔드를 Vue.js 로 바꾸고**, 새 필수 기능 **QnA 게시판**을 SPA 구조로 구현했습니다. 백엔드 REST API 는 그대로 두고(QnA 만 신규), 화면 전체를 `frontend/` 의 Vue 3 + Vite 프로젝트로 옮겼습니다. 개발 계획과 단계별 기록은 [`docs/VUE_DEV_PLAN.md`](spring-project/docs/VUE_DEV_PLAN.md).

### 14.1 기술 스택

| 구분 | 사용 기술 |
|---|---|
| 프레임워크 | Vue 3 (`<script setup>`), Vite, Vue Router (history 모드, 라우트 지연 로딩), Pinia, axios |
| 지도·드래그 | Leaflet 1.9 (OpenStreetMap), SortableJS 1.15 |
| 테스트 | Vitest + Vue Test Utils (jsdom) |
| 서버 | 기존 Spring Boot — 빌드한 `frontend/dist` 를 정적 리소스로 서빙하고, 화면 주소는 `SpaForwardController` 가 `index.html` 로 넘김 |

### 14.2 개선된 요구사항 목록

| 번호 | 분류 | 요구사항 | 상세 | 우선순위 | 비고 |
|---|---|---|---|---|---|
| F101 | 여행 | 지역별 관광지 정보 | 시도·구군 선택, 지도 마커 + 카드 목록, 페이징 | 필수 | Vue 전환 |
| F102 | 여행 | 관광지·숙박·음식점 조회 | 콘텐츠 유형 필터 | 필수 | Vue 전환 |
| F103 | 여행 | 문화시설·공연·여행코스·쇼핑 조회 | 콘텐츠 유형 필터 | 필수 | Vue 전환 |
| F104 | 여행 | 여행 계획 경로 설정 | Day 별 일정·경비·메모, 관광지 검색해 지도에 추가, 목록 드래그앤드롭 동선 변경, 공개 공유 | 추가 | Vue 전환 |
| F105 | 여행 | 회원 핫플레이스 | 사진·지도 위치·다녀온 날·유형·설명, 좋아요 | 추가 | Vue 전환 |
| F106 | 여행 | 관광 뉴스 크롤링 | 스케줄 수집 → DB → 지역·검색 조회 | 심화 | Vue 전환 |
| F107 | 회원 | 회원 관리 | 가입(아이디 중복 확인)·조회·수정·탈퇴 | 필수 | Vue 전환 |
| F108 | 회원 | 로그인 관리 | 로그인·로그아웃·아이디 찾기·비밀번호 재발급·비밀번호 변경 | 필수 | Vue 전환 |
| F109 | 커뮤니티 | 공지사항 | 관리자 등록·수정·삭제, 상단 고정, 검색 | 심화 | Vue 전환 |
| F110 | 커뮤니티 | 공유게시판 | CRUD, 댓글, 검색·페이징 | 심화 | Vue 전환 |
| F111 | 기타 | 관광지 날씨 | 5일 예보 | 기타 | Vue 전환 |
| F112 | 기타 | 관광지 사진 | 대표·근처 핫플·관광공사 사진 갤러리 | 기타 | Vue 전환 |
| F113 | 기타 | 일출·일몰 | 좌표 기반 계산 | 기타 | Vue 전환 |
| F114 | 기타 | 전기차 충전소 | 지도·충전 상태 | 기타 | Vue 전환 |
| **F115** | 커뮤니티 | **QnA 게시판** ✚ | 회원 질문 등록·수정·삭제, **관리자 답변** 등록·수정·삭제, 답변 대기/완료 상태, **비밀 질문**(작성자·관리자만 열람), 제목·내용·작성자 검색, 상태 필터, 페이징, 조회수 | **필수** | 신규 |
| F116 | 기타 | AI 여행 도우미 | Spring AI Tool 기반 질의응답 (12회차) | 추가 | Vue 전환 |
| F117 | 공통 | SPA 내비게이션 ✚ | 새로고침 없는 화면 이동, 뒤로가기·주소 공유 가능(history 모드), 로그인 필요 화면 가드, 로그인 후 원래 화면으로 복귀 | 필수 | 신규 |

| 번호 | 분류 | 요구사항 | 상세 |
|---|---|---|---|
| NF101 | UX | 사용 편의 | 로딩 스켈레톤, 빈 상태 안내, 오류 토스트, 폼 실시간 검증 |
| NF102 | UI | 가용성 | 375px~데스크톱 반응형, 키보드 조작 |
| NF103 | 효율 | 응답성 | 라우트 단위 코드 분할(지연 로딩), 검색 입력 디바운스, 지도 마커 레이어 교체 |
| NF104 | 효율 | 정확성 | 공공데이터 API 원본 사용, 키 없을 때 "샘플 데이터" 명시 |
| NF105 ✚ | 보안 | 안전성 | 사용자 입력은 텍스트 바인딩만 사용(`v-html` 0건), 세션 쿠키 HttpOnly, 권한은 서버에서 최종 판단 |

### 14.3 구조

```mermaid
flowchart LR
  subgraph dev[개발]
    B1[브라우저 :5173] --> V[Vite dev server]
    V -->|/api /uploads /sample 프록시| S1[Spring Boot :8080]
  end
  subgraph prod[배포·시연]
    B2[브라우저 :8080] --> S2[Spring Boot]
    S2 -->|정적 파일| D[frontend/dist]
    S2 -->|SPA 주소 → index.html| D
    S2 -->|/api/**| C[RestController → Service → Mapper → MySQL]
  end
```

| 레이어 | 위치 (`frontend/src/`) | 책임 |
|---|---|---|
| View | `views/**` | 라우트 단위 화면 |
| Component | `components/**` | 재사용 UI (페이저·카드·위젯·모달·Day 열) |
| Store | `stores/**` (Pinia) | 로그인 회원, 토스트, 확인 모달, 계획에 담기 모달 |
| API | `api/**` | axios 인스턴스 + 도메인별 함수 — 화면은 URL 을 직접 쓰지 않음 |
| Composable | `composables/**` | 지도·드래그·목록 쿼리 동기화·디바운스·등장 애니메이션 |
| Router | `router/` | 라우트·지연 로딩·가드(로그인·관리자) |
| Server | Spring | Controller → Service → Mapper (기존 MVC 그대로) |

### 14.4 실행 방법

```powershell
# 1) DB : sql/06_qna.sql 까지 실행 (8장)
# 2) 서버 (spring-project/)
./mvnw spring-boot:run
# 3-a) 개발 : 프론트 (frontend/)  →  http://localhost:5173
npm install
npm run dev
# 3-b) 시연 : 빌드 후 서버만  →  http://localhost:8080
npm run build
```
서버가 읽는 빌드 폴더는 `application.properties` 의 `spring.web.resources.static-locations` (`classpath:/static/` + `file:${FRONTEND_DIST:../frontend/dist/}`) 입니다. 샘플 핫플 사진(`/sample/**`)이 사라지지 않도록 `classpath:/static/` 을 함께 둡니다.

### 14.5 QnA 게시판 (F115)

| 항목 | 정책 |
|---|---|
| 질문 작성 | 로그인 회원. 제목 1~100자, 내용 1~3000자, 비밀 여부 |
| 질문 수정 | 작성자만, **답변이 달리기 전까지만** (이후 409 "답변이 달린 질문은 수정할 수 없어요.") |
| 질문 삭제 | 작성자 또는 관리자 (답변도 함께 삭제 — FK CASCADE) |
| 답변 | **관리자만** 등록·수정·삭제. 질문 하나에 여러 답변 허용 |
| 상태 | 답변 수 > 0 이면 `ANSWERED`, 아니면 `WAITING` (조회 시 계산, 컬럼 없음) |
| 비밀 질문 | 목록에서는 제목을 "비밀 질문이에요"로 가림, 상세는 작성자·관리자만 (그 외 403) |
| 검색 | `key`(title/content/writer) · `word` · `status` · 페이징, 조회수는 세션당 1회 |

| Method | URL | 권한 |
|---|---|---|
| GET | `/api/qna?key=&word=&status=&page=&size=` | 공개 |
| GET | `/api/qna/{id}` | 공개 (비밀글은 작성자·관리자) |
| POST · PUT · DELETE | `/api/qna`, `/api/qna/{id}` | 🔒 작성자 (삭제는 관리자도) |
| POST | `/api/qna/{id}/answers` | 관리자 |
| PUT · DELETE | `/api/qna/answers/{answerId}` | 관리자 |

검색 컬럼은 MyBatis `<choose>` 화이트리스트로만 고르고(`${}` 미사용), 비밀글·권한 판정은 모두 서비스에서 합니다. 목록 조건은 주소(`?page=&key=&word=&status=`)와 동기화돼서 뒤로가기를 해도 검색 상태가 유지됩니다. 전체 명세는 [`docs/API.md`](spring-project/docs/API.md).

### 14.6 실행 화면 (Vue)

| 메인 | 관광지 찾기 (부산 · 숙박) |
|---|---|
| ![메인](spring-project/docs/screenshots/vue_01_main.jpg) | ![관광지 찾기](spring-project/docs/screenshots/vue_02_attraction_list.jpg) |

| 관광지 상세 | 여행 계획 에디터 |
|---|---|
| ![관광지 상세](spring-project/docs/screenshots/vue_03_attraction_detail.jpg) | ![계획 에디터](spring-project/docs/screenshots/vue_04_plan_editor.jpg) |

| 핫플 등록 | 자유게시판 · 공지 |
|---|---|
| ![핫플 등록](spring-project/docs/screenshots/vue_05_hotplace_form.jpg) | ![자유게시판](spring-project/docs/screenshots/vue_06_board.jpg) ![공지](spring-project/docs/screenshots/vue_07_notice.jpg) |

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

> 모든 캡처는 `npm run build` 후 `:8080` 단독 실행에서 1280px 폭(모바일 1장은 375px)으로 찍은 실제 화면입니다.

### 14.7 전환하며 신경 쓴 점

- **세션 로그인 유지** : JWT 대신 기존 세션 쿠키를 그대로 씁니다. 앱 첫 진입에 `/api/auth/me` 로 로그인 상태를 확인하고(Pinia 메모리에만 보관, `localStorage` 에는 아이디 저장 옵션의 아이디 문자열만), 라우터 가드가 로그인·관리자 화면을 막고 로그인 후 `redirect` 로 돌아옵니다(내부 경로만 허용해 오픈 리다이렉트 방지).
- **지도·드래그 수명주기** : Leaflet 은 `ref` 가 아니라 일반 변수로 들고(프록시 오동작 방지) 언마운트 때 `map.remove()`, 마커는 레이어 그룹 하나를 교체합니다. SortableJS 는 드래그가 끝나면 옮겨진 DOM 을 원위치로 되돌린 뒤 데이터 배열을 재정렬해서 Vue 가 다시 그리게 합니다(Day 사이 이동 포함).
- **쿼리 동기화** : 목록 화면의 검색 조건을 주소 쿼리와 맞춰 새로고침·뒤로가기·링크 공유가 됩니다 (`useListQuery`).
- **XSS** : 게시글·댓글·QnA·뉴스·AI 답변은 `{{ }}` 텍스트 바인딩만 쓰고 `v-html` 은 0건입니다. 외부 HTML(관광지 소개·홈페이지)은 `DOMParser` 로 텍스트만 뽑고, 지도 팝업은 DOM 노드에 `textContent` 로 만듭니다. 프론트에는 외부 API 키가 없습니다.
- **SPA 서빙** : 페이지 컨트롤러 9개·템플릿·Thymeleaf 의존성을 지우고 `SpaForwardController` 하나로 화면 주소를 `index.html` 에 넘깁니다. 인터셉터는 API 만 보호(JSON 401/403)하고 화면 보호는 라우터 가드가 맡으며, 최종 권한 판단은 서버가 합니다.

### 14.8 알려진 한계

- 프론트 단위 테스트는 유틸·`PagerNav`·라우터 가드·계획 유틸에 한정됩니다. 목록·상세·폼 화면은 컴포넌트 테스트 없이 브라우저에서 직접 확인했습니다.
- 계획 에디터의 모바일 하단 시트 펼침 동작과 실제 파일 선택 창을 통한 사진 업로드는 직접 눌러 보지 않았습니다 (업로드는 입력 요소에 파일을 넣어 확인).
- 날씨·AI(LLM) 는 키 없이 시연했습니다 (날씨 안내 문구, AI 는 플래너 규칙 모드). 키가 있을 때의 화면은 이번에 확인하지 않았습니다.
- 서버를 `frontend/dist` 없이 띄우면 화면이 비어 있습니다 — 먼저 `npm run build` 가 필요합니다.
