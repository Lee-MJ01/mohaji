# EnjoyTrip – Web Spring 관통 프로젝트 (7회차)

공공데이터(한국관광공사 국문 관광정보)를 활용한 **지역 관광지 탐색 서비스**입니다.
6회차(DB PJT)에서 Servlet + JDBC 로 만든 EnjoyTrip 의 Back-End 를 **Spring Boot + MyBatis + REST API** 구조로 바꾸고, 화면을 새로 디자인했습니다.

- 진행일 : 2026.11.13
- 구현 범위 : 명세서 **필수 기능** (F101 · F102 · F103 · F107 · F108)
- 실행 주소 : http://localhost:8080
- 남은 기능 개발 계획 : [`docs/DEV_PLAN.md`](spring-project/docs/DEV_PLAN.md) · 구현 가이드 : [`docs/IMPLEMENTATION_GUIDE.md`](spring-project/docs/IMPLEMENTATION_GUIDE.md) · 디자인(시안 C 포스트카드 확정) : [`docs/mockups/`](spring-project/docs/mockups/index.html)

![메인](spring-project/docs/screenshots/01_main.jpg)

---

## 1. 기술 스택

| 구분 | 사용 기술 |
|---|---|
| Back-End | Java 21, Spring Boot 4.1.2 (Spring MVC), MyBatis (mybatis-spring-boot-starter 4.0.0), Lombok |
| View | Thymeleaf (화면 틀) + Vanilla JS (`fetch` 로 REST API 호출) |
| DB | MySQL 8.x (`ssafy_trip`, 계정 `ssafy` / `ssafy`) |
| 지도 | Leaflet 1.9 + OpenStreetMap (키 불필요) |
| 빌드 / 도구 | Maven (Maven Wrapper 포함), STS 5 (Spring Tools for Eclipse) |

---

## 2. 개선된 요구사항 목록

### 기능적 요구사항

| 번호 | 분류 | 요구사항명 | 요구사항 상세 | 우선순위 | 구현 |
|---|---|---|---|---|---|
| F101 | 여행 | 지역별 관광지 정보 | 시·도 / 구·군을 골라 관광지 목록을 카드와 지도 마커로 함께 표시. 메인에 시·도별 관광지 수 표시 | 필수 | ✅ |
| F102 | 여행 | 관광지·숙박·음식점 조회 | 콘텐츠 유형(관광지 12, 숙박 32, 음식점 39) 칩으로 필터 | 필수 | ✅ |
| F103 | 여행 | 문화시설·공연·여행코스·쇼핑 조회 | 콘텐츠 유형(14, 15, 25, 38, 28) 필터 + 이름 키워드 검색 + 페이징(12개씩) | 필수 | ✅ |
| F103-1 | 여행 | 관광지 상세 *(추가)* | 사진, 소개, 주소·전화·홈페이지, 위치 지도 | 필수 보완 | ✅ |
| F103-2 | 여행 | 오늘의 발견 *(추가)* | 메인에서 사진이 있는 관광지를 무작위로 추천, 다시 고르기 | 필수 보완 | ✅ |
| F107 | 회원 | 회원 관리 | 회원가입(아이디 실시간 중복 확인, 관심 지역), 내 정보 조회, 수정(비밀번호 선택 변경), 탈퇴 | 필수 | ✅ |
| F108 | 회원 | 로그인 관리 | 로그인(아이디 저장), 로그아웃, 아이디 찾기(일부 마스킹), 비밀번호 찾기(임시 비밀번호 발급) | 필수 | ✅ |
| F104 | 여행 | 여행 계획 경로 설정 | 관광지로 여행 계획·경로 저장 | 추가 | – |
| F105 | 여행 | 회원 hotplace 등록 | 지도·사진으로 핫플레이스 등록 | 추가 | – |
| F106 | 여행 | 관광지 뉴스 크롤링 | 관련 뉴스를 크롤링해 DB 저장 | 심화 | – |
| F109 · F110 | 커뮤니티 | 공지사항 · 공유게시판 | 게시글 CRUD | 심화 | – |

### 비기능적 요구사항

| 번호 | 분류 | 요구사항명 | 요구사항 상세 | 적용 내용 |
|---|---|---|---|---|
| NF101 | UX | 사용 편의성 | 사전 지식 없이도 쓸 수 있어야 함 | 메인 한 줄 검색바, 테마 토글, 목록↔지도 연동 강조, 입력 즉시 검증 메시지 |
| NF102 | UI | 가용성 | 어떤 기기에서도 사용 가능 | 반응형 레이아웃 (1080 / 860 / 540px 기준) |
| NF103 | 효율성 | 응답성 | 조회 결과를 빠르게 응답 | 페이징 + `LIMIT/OFFSET`, 목록 조회 시 필요한 컬럼만 SELECT, `(area_code, si_gun_gu_code, content_type_id)` 복합 인덱스 |
| NF104 | 효율성 | 정확성 | 신뢰할 수 있는 공공데이터 사용 | 콘텐츠 유형 39 명칭 보정, 구군 조인을 `(sido_code, gugun_code)` 로 연결 |
| NF105 | 보안 *(추가)* | 계정 보호 | 비밀번호 노출·세션 탈취 방지 | SHA-256 해시 저장, 응답 JSON 에서 비밀번호 제외, 로그인 시 세션 ID 재발급, 로그인 필요 기능은 인터셉터로 보호 |

---

## 3. 6회차 대비 변경점

| 항목 | 6회차 (DB PJT) | 7회차 (Spring PJT) |
|---|---|---|
| 프레임워크 | Servlet + JSP | **Spring Boot (Spring MVC)** |
| DB 연동 | JDBC `DBUtil` + `PreparedStatement` + DAO 구현체 | **MyBatis Mapper 인터페이스 + XML** (동적 SQL `<where>`, `<if>`, `<set>`) |
| 객체 관리 | 싱글턴 직접 구현 (`getInstance()`) | **Spring Bean + 생성자 주입** (`@Service`, `@RequiredArgsConstructor`) |
| 요청 처리 | `action` 파라미터로 분기하는 FrontController | **`@RestController` + REST API** (`GET/POST/PUT/DELETE /api/**`) |
| 화면 | JSP 에서 서버가 데이터까지 렌더링 | Thymeleaf 는 화면 틀만, 데이터는 JS 가 REST API 로 조회 |
| 로그인 확인 | `LoginFilter` | **`HandlerInterceptor`** (`LoginInterceptor`) |
| 예외 처리 | 서블릿마다 try-catch | **`@RestControllerAdvice`** 로 `{ "message": ... }` 일관 응답 |
| 빌드 | 수동 war + Tomcat 등록 | Maven + 내장 Tomcat (`SpringProjectApplication` 실행) |

---

## 4. 프로젝트 구조

```
spring-project/                        ← Git 저장소 루트 (이 README)
└─ spring-project/                     ← Spring Boot 애플리케이션
   ├─ pom.xml, mvnw, mvnw.cmd
   ├─ docs/
   │  ├─ API.md                        REST API 명세
   │  ├─ DB.md                         DB 구축 방법, 테이블 설명
   │  └─ screenshots/                  실행 화면
   └─ src/main
      ├─ java/com/ssafy/bu0305
      │  ├─ SpringProjectApplication.java
      │  ├─ config        WebConfig, LoginInterceptor, SessionConst
      │  ├─ controller    PageController (화면)
      │  │  └─ api        AttractionRestController, RegionRestController,
      │  │                MemberRestController, AuthRestController
      │  ├─ exception     ApiException, ApiExceptionHandler
      │  ├─ model
      │  │  ├─ dto        Attraction, Sido, Gugun, ContentType, Member, SearchCondition, PageResponse
      │  │  ├─ mapper     AttractionMapper, RegionMapper, MemberMapper (@Mapper)
      │  │  └─ service    AttractionService, RegionService, MemberService (+Impl)
      │  └─ util          PasswordUtil
      └─ resources
         ├─ application.properties
         ├─ mappers/      AttractionMapper.xml, RegionMapper.xml, MemberMapper.xml
         ├─ sql/          00_create_user.sql ~ 03_enjoytrip.sql
         ├─ templates/    fragments/layout.html, index.html, attraction/*, member/*, error/*
         └─ static/       css/app.css, js/common.js, main.js, attraction-*.js, member.js
```

### 요청 흐름

```
[브라우저]
  ├─ GET /attractions ───────────▶ PageController ──▶ Thymeleaf 템플릿 (화면 틀)
  └─ fetch('/api/attractions?…') ▶ AttractionRestController
                                      └▶ AttractionService(Impl)
                                           └▶ AttractionMapper (MyBatis XML) ──▶ MySQL
                                   ◀── JSON { items, total, page, size, totalPages }
```

---

## 5. 클래스 다이어그램 (Spring & MyBatis)

Controller → Service(인터페이스/구현체) → Mapper(MyBatis) 3계층으로 나누고, 의존성은 모두 생성자 주입으로 연결했습니다.

![클래스 다이어그램](spring-project/docs/class_diagram.png)

**DTO**

![DTO](spring-project/docs/class_diagram_dto.png)

<details>
<summary>Mermaid 원본</summary>

```mermaid
classDiagram
direction LR

class PageController {
  +index() String
  +attractionList() String
  +attractionDetail(no, model) String
  +join() String
  +login() String
  +mypage() String
  +modify() String
  +findId() String
  +findPw() String
}

class AttractionRestController {
  -AttractionService attractionService
  +search(SearchCondition) PageResponse~Attraction~
  +random(size) List~Attraction~
  +detail(no) Attraction
}
class RegionRestController {
  -RegionService regionService
  +sidos() List~Sido~
  +guguns(sidoCode) List~Gugun~
  +contentTypes() List~ContentType~
}
class MemberRestController {
  -MemberService memberService
  +join(Member) Map
  +exists(userId) Map
  +me(login) Member
  +modify(login, Member, session) Member
  +withdraw(login, session) Map
  +findId(Member) Map
  +findPw(Member) Map
}
class AuthRestController {
  -MemberService memberService
  +login(Member, request) Member
  +logout(request) Map
  +me(session) Member
}

class AttractionService {
  <<interface>>
  +search(SearchCondition) PageResponse~Attraction~
  +getAttraction(no) Attraction
  +getRecommendations(size) List~Attraction~
}
class RegionService {
  <<interface>>
  +getSidos() List~Sido~
  +getGuguns(sidoCode) List~Gugun~
  +getContentTypes() List~ContentType~
}
class MemberService {
  <<interface>>
  +join(Member)
  +existsUserId(userId) boolean
  +getMember(userId) Member
  +modify(Member)
  +withdraw(userId)
  +login(userId, userPw) Member
  +findUserId(Member) String
  +resetPassword(Member) String
}
class AttractionServiceImpl
class RegionServiceImpl
class MemberServiceImpl

class AttractionMapper {
  <<Mapper>>
  +selectList(SearchCondition) List~Attraction~
  +count(SearchCondition) int
  +selectByNo(no) Attraction
  +selectRandom(size) List~Attraction~
}
class RegionMapper {
  <<Mapper>>
  +selectSidos() List~Sido~
  +selectGuguns(sidoCode) List~Gugun~
  +selectContentTypes() List~ContentType~
}
class MemberMapper {
  <<Mapper>>
  +insert(Member) int
  +selectById(userId) Member
  +countById(userId) int
  +countByEmail(emailId, emailDomain) int
  +update(Member) int
  +delete(userId) int
  +findUserId(Member) String
  +countForPasswordReset(Member) int
  +updatePassword(userId, userPw) int
}

class LoginInterceptor {
  <<HandlerInterceptor>>
  +preHandle() boolean
}
class WebConfig {
  <<WebMvcConfigurer>>
  +addInterceptors(registry)
}
class ApiExceptionHandler {
  <<RestControllerAdvice>>
}
class PasswordUtil {
  +hash(raw)$ String
  +matches(raw, hashed)$ boolean
  +tempPassword(length)$ String
}

AttractionRestController --> AttractionService
RegionRestController --> RegionService
MemberRestController --> MemberService
AuthRestController --> MemberService

AttractionService <|.. AttractionServiceImpl
RegionService <|.. RegionServiceImpl
MemberService <|.. MemberServiceImpl

AttractionServiceImpl --> AttractionMapper
RegionServiceImpl --> RegionMapper
MemberServiceImpl --> MemberMapper
MemberServiceImpl ..> PasswordUtil

WebConfig ..> LoginInterceptor
```

```mermaid
classDiagram
class Attraction {
  int no
  Integer contentId
  String title
  Integer contentTypeId
  Integer areaCode
  Integer siGunGuCode
  String firstImage1, firstImage2
  Double latitude, longitude
  String tel, addr1, addr2, homepage, overview
  String sidoName, gugunName, contentTypeName
}
class Member {
  String userId
  String userName
  String userPw «WRITE_ONLY»
  String emailId, emailDomain
  Integer sidoCode, gugunCode
  LocalDateTime joinDate
  String sidoName, gugunName
}
class SearchCondition {
  Integer sidoCode, gugunCode, contentTypeId
  String keyword
  int page = 1
  int size = 12
  +getOffset() int
}
class PageResponse~T~ {
  List~T~ items
  int total, page, size
  +getTotalPages() int
}
class Sido {
  int sidoCode
  String sidoName
  int attractionCount
}
class Gugun {
  int sidoCode
  int gugunCode
  String gugunName
}
class ContentType {
  int contentTypeId
  String contentTypeName
}
```

</details>

---

## 6. REST API 요약

전체 명세는 [`docs/API.md`](spring-project/docs/API.md) 에 있습니다. 실패 응답은 모두 `{ "message": "..." }` 형식입니다.

| Method | URL | 설명 | 기능 |
|---|---|---|---|
| GET | `/api/regions/sidos` | 시·도 목록 (+관광지 수) | F101 |
| GET | `/api/regions/sidos/{sidoCode}/guguns` | 구·군 목록 | F101 |
| GET | `/api/attractions?sidoCode=&gugunCode=&contentTypeId=&keyword=&page=&size=` | 관광지 검색 + 페이징 | F101~F103 |
| GET | `/api/attractions/{no}` | 관광지 상세 | F101 |
| GET | `/api/attractions/random?size=` | 메인 추천 | F101 |
| POST | `/api/members` | 회원가입 | F107 |
| GET | `/api/members/exists?userId=` | 아이디 중복 확인 | F107 |
| GET · PUT · DELETE | `/api/members/me` 🔒 | 내 정보 조회 · 수정 · 탈퇴 | F107 |
| POST | `/api/auth/login` · `/api/auth/logout` | 로그인 · 로그아웃 | F108 |
| POST | `/api/members/find-id` · `/api/members/find-pw` | 아이디 찾기 · 임시 비밀번호 발급 | F108 |

🔒 : 로그인 필요 (`LoginInterceptor` 가 비로그인 요청에 401 응답, 화면은 로그인 페이지로 이동)

---

## 7. DB

제공된 `ssafy_trip` 스키마(sidos · guguns · contenttypes · attractions)에 회원 테이블 `members` 를 추가했습니다. 자세한 내용은 [`docs/DB.md`](spring-project/docs/DB.md) 참고.

![ERD](spring-project/docs/ssafy_trip_erd.png)

```
sidos (sido_code) 1 ── N guguns (sido_code)
sidos (sido_code) 1 ── N attractions (area_code)
guguns (sido_code, gugun_code) 1 ── N attractions (area_code, si_gun_gu_code)
contenttypes      1 ── N attractions (content_type_id)
sidos (sido_code) 1 ── N members (sido_code)      ← 추가
```

| 파일 (`src/main/resources/sql/`) | 내용 |
|---|---|
| `00_create_user.sql` | (선택) DB 계정 `ssafy` / `ssafy` 생성 |
| `01_schema.sql` | 제공 스키마 |
| `02_dump.sql` | 제공 데이터 (관광지 50,915건) |
| `03_enjoytrip.sql` | 콘텐츠 유형 39 명칭 보정, `members` 테이블, 검색 인덱스, 테스트 계정 |

---

## 8. 실행 방법

1. **DB 구축** – MySQL Workbench 에서 `spring-project/src/main/resources/sql/` 의 스크립트를 `00` → `03` 순서로 실행합니다. (`02_dump.sql` 은 15MB 라 STS 에디터로 열지 말고 Workbench 의 *File → Run SQL Script* 로 실행하세요.)
2. **프로젝트 불러오기** – STS 에서 *File → Import → Existing Maven Projects* → `spring-project/spring-project` 선택
3. **실행** – `SpringProjectApplication` 실행 (Boot Dashboard 또는 *Run As → Spring Boot App*)
   - 터미널에서는 `cd spring-project && ./mvnw spring-boot:run` (Windows: `mvnw.cmd spring-boot:run`)
4. **접속** – http://localhost:8080

- DB 접속 정보 : `application.properties` → `jdbc:mysql://localhost:3306/ssafy_trip`, `ssafy` / `ssafy`
- 테스트 회원 : 아이디 `ssafy` / 비밀번호 `ssafy`

---

## 9. 실행 화면

### 9.1 메인 (F101)
검색바에서 지역·테마·장소 이름으로 바로 찾고, 오늘의 추천 / 지역별(관광지 수) / 테마별로 둘러볼 수 있습니다. *(맨 위 이미지 참고)*

### 9.2 관광지 찾기 (F101 · F102 · F103)
부산 + 음식점 조건 검색 결과 597곳. 카드에 마우스를 올리면 지도의 해당 마커가 강조됩니다. 조건은 URL 쿼리에 남아 새로고침·공유해도 그대로 유지됩니다.

![관광지 찾기](spring-project/docs/screenshots/02_attraction_list.jpg)

### 9.3 관광지 상세
![관광지 상세](spring-project/docs/screenshots/03_attraction_detail.jpg)

### 9.4 회원가입 (F107)
아이디 실시간 중복 확인, 비밀번호 확인, 관심 지역(시·도 → 구·군 연동) 선택

![회원가입](spring-project/docs/screenshots/04_join.jpg)

### 9.5 로그인 (F108)
| 로그인 (아이디 저장) | 아이디 찾기 (일부 마스킹) | 비밀번호 찾기 (임시 비밀번호 발급) |
|---|---|---|
| ![로그인](spring-project/docs/screenshots/05_login.jpg) | ![아이디 찾기](spring-project/docs/screenshots/06_find_id.jpg) | ![비밀번호 찾기](spring-project/docs/screenshots/07_find_pw.jpg) |

### 9.6 내 정보 조회 · 수정 · 탈퇴 (F107)
| 내 정보 | 정보 수정 |
|---|---|
| ![내 정보](spring-project/docs/screenshots/08_mypage.jpg) | ![정보 수정](spring-project/docs/screenshots/09_modify.jpg) |

---

## 10. 구현하며 신경 쓴 점

- **구군 코드 중복** : `guguns.gugun_code` 는 시·도마다 1부터 반복됩니다. 그래서 구군 조인은 항상 `(sido_code, gugun_code)` 두 컬럼으로 연결하고, 짝이 없는 관광지가 빠지지 않도록 `LEFT JOIN` 했습니다.
- **키워드 검색** : `%`, `_` 를 일반 문자로 검색되도록 이스케이프했습니다. (예: `100%` 검색)
- **목록 정렬** : 사진이 있는 관광지를 먼저 보여 줘서 첫 화면이 비어 보이지 않게 했습니다.
- **비밀번호** : SHA-256 해시로 저장(`PasswordUtil`, MySQL `SHA2(pw, 256)` 과 같은 값)하고, `Member.userPw` 는 `@JsonProperty(WRITE_ONLY)` 로 응답에 절대 포함되지 않습니다.
- **세션** : 로그인 성공 시 `changeSessionId()` 로 세션 ID 를 새로 발급하고, 정보 수정 후에는 세션의 회원 정보도 갱신합니다.
- **디자인** : 여행 일정 공유 서비스 [GachiTrip](https://gachitrip.app/) 의 레이아웃을 참고해 흰 바탕 · 코랄 포인트 · 손글씨 강조 헤드라인 · 알약형 검색바 스타일로 새로 디자인했습니다.
