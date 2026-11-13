# EnjoyTrip REST API 명세 (필수 기능)

화면(View)은 `PageController` 가 Thymeleaf 템플릿만 돌려주고, 데이터는 각 화면 JS(`static/js/*.js`)가 아래 REST API 로 가져온다.

- 요청/응답 본문 : JSON (UTF-8)
- 실패 응답 : `{ "message": "사용자에게 보여줄 문구" }` + 알맞은 HTTP 상태 코드 (400, 401, 404, 409, 500)
- 로그인 상태 : HttpSession 의 `loginMember` (비밀번호 제외 Member)
- 🔒 표시 : 로그인 필요 (`LoginInterceptor` 가 401 응답)

## 화면 URL

| URL | 템플릿 | 기능 |
|---|---|---|
| `/` | index.html | 메인 (빠른 검색, 테마, 추천, 지역) |
| `/attractions` | attraction/list.html | 관광지 찾기 (F101~F103) |
| `/attractions/{no}` | attraction/detail.html | 관광지 상세 |
| `/members/join` | member/join.html | 회원가입 (F107) |
| `/members/login` | member/login.html | 로그인 (F108) |
| `/members/find-id` | member/find-id.html | 아이디 찾기 (F108) |
| `/members/find-pw` | member/find-pw.html | 비밀번호 찾기 (F108) |
| `/members/mypage` 🔒 | member/mypage.html | 내 정보 조회·탈퇴 (F107) |
| `/members/modify` 🔒 | member/modify.html | 내 정보 수정 (F107) |

## 코드

| Method | URL | 응답 |
|---|---|---|
| GET | `/api/regions/sidos` | `[{ sidoCode, sidoName, attractionCount }]` |
| GET | `/api/regions/sidos/{sidoCode}/guguns` | `[{ sidoCode, gugunCode, gugunName }]` |
| GET | `/api/content-types` | `[{ contentTypeId, contentTypeName }]` |

## 관광지 (F101 ~ F103)

| Method | URL | 설명 |
|---|---|---|
| GET | `/api/attractions?sidoCode=&gugunCode=&contentTypeId=&keyword=&page=1&size=12` | 조건 검색 → `{ items: [Attraction], total, page, size, totalPages }` |
| GET | `/api/attractions/{no}` | 상세 → `Attraction` (없으면 404) |
| GET | `/api/attractions/random?size=8` | 메인 추천 (이미지 있는 곳 무작위) → `[Attraction]` |

`Attraction` : `no, contentId, title, contentTypeId, contentTypeName, areaCode, siGunGuCode, sidoName, gugunName, firstImage1, firstImage2, latitude, longitude, tel, addr1, addr2, homepage, overview`

## 회원 (F107)

| Method | URL | 요청 | 응답 |
|---|---|---|---|
| GET | `/api/members/exists?userId=` | | `{ exists: boolean }` |
| POST | `/api/members` | `{ userId, userPw, userName, emailId, emailDomain, sidoCode?, gugunCode? }` | 201 (중복 아이디·이메일 409) |
| GET 🔒 | `/api/members/me` | | `Member` (비밀번호 제외) |
| PUT 🔒 | `/api/members/me` | `{ userName, emailId, emailDomain, sidoCode?, gugunCode?, userPw? }` | 200 (userPw 가 있으면 비밀번호도 변경, 세션 정보 갱신) |
| DELETE 🔒 | `/api/members/me` | | 200 (세션 만료) |

`Member` : `userId, userName, emailId, emailDomain, sidoCode, gugunCode, sidoName, gugunName, joinDate`

## 로그인 (F108)

| Method | URL | 요청 | 응답 |
|---|---|---|---|
| POST | `/api/auth/login` | `{ userId, userPw }` | `Member` + 세션 저장 (틀리면 401) |
| POST | `/api/auth/logout` | | 200 (세션 만료) |
| GET | `/api/auth/me` | | 로그인 회원 (비로그인 401) |
| POST | `/api/members/find-id` | `{ userName, emailId, emailDomain }` | `{ userId }` (일부 마스킹, 없으면 404) |
| POST | `/api/members/find-pw` | `{ userId, userName, emailId, emailDomain }` | `{ tempPassword }` (DB 에는 해시로 저장, 없으면 404) |

## 입력 규칙

- 아이디 : 영문 소문자·숫자 4~20자
- 비밀번호 : 8자 이상, SHA-256 해시로 저장 (`PasswordUtil`, MySQL `SHA2(pw, 256)` 과 같은 값)
- 이메일 : (email_id, email_domain) 조합이 유일
