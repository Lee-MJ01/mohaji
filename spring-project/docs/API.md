# EnjoyTrip REST API 명세

화면(View)은 `*PageController` 가 Thymeleaf 템플릿만 돌려주고, 데이터는 각 화면 JS(`static/js/*.js`)가 아래 REST API 로 가져온다.

- 요청/응답 본문 : JSON (UTF-8). 사진 업로드만 `multipart/form-data`
- 실패 응답 : `{ "message": "사용자에게 보여줄 문구" }` + HTTP 상태 코드
  `400` 검증 · `401` 로그인 필요 · `403` 권한 없음 · `404` 없음 · `409` 충돌 · `413` 파일 용량 · `502` 외부 API 장애
- 로그인 상태 : 사용자는 HttpSession 의 `loginMember`, 관리자는 **별도 키 `loginAdmin`** (둘 다 비밀번호 제외 `Member`). 관리자 계정(`role=ADMIN`)은 사용자 로그인 불가, 일반 회원은 관리자 로그인 불가
- 🔒 사용자 로그인 필요 · 🔐 관리자 세션 필요 (`AdminInterceptor` 가 `/api/admin/**` 를 보호, 관리자 세션이 없으면 401 — 로그인 API 제외). 관리자 API 는 아래 [관리자](#관리자-3단계--관리자-분리) 절
- 목록 응답 : `{ items: [...], total, page, size, totalPages }`

## 화면 URL

| URL | 템플릿 | 기능 |
|---|---|---|
| `/` | index.html | 메인 (검색, 폴라로이드, 엽서, 탑승권, 여행 노트, 핫플, 커뮤니티) |
| `/attractions`, `/attractions/{no}` | attraction/list·detail | 관광지 찾기·상세 (F101~F103, F111~F114 위젯) |
| `/plans` 🔒, `/plans/new` 🔒, `/plans/{id}/edit` 🔒, `/plans/{id}` | plan/list·editor·view | 여행 계획 (F104) — 보기는 공개 계획이면 누구나 |
| `/hotplaces`, `/hotplaces/{id}`, `/hotplaces/new` 🔒, `/hotplaces/{id}/edit` 🔒 | hotplace/* | 핫플레이스 (F105) |
| `/boards`, `/boards/{id}`, `/boards/new` 🔒, `/boards/{id}/edit` 🔒 | board/* | 공유게시판 (F110) |
| `/notices`, `/notices/{id}` | notice/* | 공지사항 (F109) — 쓰기·수정·삭제는 관리자 화면 |
| `/news` | news/list.html | 관광 뉴스 (F106) |
| `/chargers` | charger/list.html | 전기차 충전소 (F114) |
| `/members/join` · `login` · `find-id` · `find-pw` · `mypage` 🔒 · `modify` 🔒 | member/* | 회원 (F107, F108) |
| `/admin/login`, `/admin`, `/admin/notices`, `/admin/qna`, `/admin/contents`, `/admin/attractions`, `/admin/news`, `/admin/accounts` … | `admin.html` (별도 SPA) | 관리자 화면 — 사용자 화면과 다른 빌드 엔트리. Spring 이 `/admin`, `/admin/**` 를 `admin.html` 로 포워딩 |

## 코드

| Method | URL | 응답 |
|---|---|---|
| GET | `/api/regions/sidos` | `[{ sidoCode, sidoName, attractionCount }]` |
| GET | `/api/regions/sidos/{sidoCode}/guguns` | `[{ sidoCode, gugunCode, gugunName }]` |
| GET | `/api/content-types` | `[{ contentTypeId, contentTypeName }]` |

## 관광지 (F101 ~ F103, F111 ~ F113)

| Method | URL | 설명 |
|---|---|---|
| GET | `/api/attractions?sidoCode=&gugunCode=&contentTypeId=&keyword=&page=1&size=12` | 조건 검색 → 목록 |
| GET | `/api/attractions/{no}` | 상세 → `Attraction` (없으면 404) |
| GET | `/api/attractions/random?size=6` | 메인 추천 (사진 있는 곳 무작위) |
| GET | `/api/attractions/{no}/photos` | F112 추천 사진 → `[{ url, source: "TOUR_API"\|"HOTPLACE", title, hotplaceId }]` (대표 사진 + 반경 3km 회원 핫플 + 키가 있으면 관광공사 사진) |
| GET | `/api/attractions/{no}/nearby?type=attraction\|hotplace&size=6` | 반경 5km 근처 관광지 / 핫플 (`distanceKm` 포함, 거리순) |
| GET | `/api/weather?lat=&lng=` | F111 5일 일별 날씨 → `{ available, message, days: [{ date, min, max, pop, icon, description }] }`. 키가 없으면 `available:false` + 안내 문구 (`ENJOYTRIP_MOCK=true` 면 샘플, `message:"샘플 데이터"`) |
| GET | `/api/sun?lat=&lng=&date=2026-12-22` | F113 일출·일몰 계산 → `{ sunrise:"07:44", sunset:"17:18", dayLengthMinutes:573 }` (date 생략 시 오늘) |

`Attraction` : `no, contentId, title, contentTypeId, contentTypeName, areaCode, siGunGuCode, sidoName, gugunName, firstImage1, firstImage2, latitude, longitude, tel, addr1, addr2, homepage, overview, distanceKm(근처 조회 시)`

## 회원 (F107) · 로그인 (F108)

| Method | URL | 요청 | 응답 |
|---|---|---|---|
| GET | `/api/members/exists?userId=` | | `{ exists }` |
| POST | `/api/members` | `{ userId, userPw, userName, emailId, emailDomain, sidoCode?, gugunCode? }` | 201 (중복 409) |
| GET 🔒 | `/api/members/me` | | `Member` |
| GET 🔒 | `/api/members/me/stats` | | `{ plans, hotplaces, boards }` (마이페이지 태그) |
| PUT 🔒 | `/api/members/me` | `{ userName, emailId, emailDomain, sidoCode?, gugunCode?, userPw? }` | `Member` |
| DELETE 🔒 | `/api/members/me` | | 200 (핫플 사진 파일도 삭제, 세션 만료) |
| POST | `/api/auth/login` · `/api/auth/logout` | `{ userId, userPw }` | `Member` (틀리면 401) |
| GET | `/api/auth/me` | | 로그인 회원 (비로그인 401) |
| POST | `/api/members/find-id` · `/find-pw` | `{ userName, emailId, emailDomain, userId? }` | `{ userId }` · `{ tempPassword }` |

`Member` : `userId, userName, emailId, emailDomain, sidoCode, gugunCode, sidoName, gugunName, joinDate, role`

## 공유게시판 (F110)

| Method | URL | 권한 | 설명 |
|---|---|---|---|
| GET | `/api/boards?field=TITLE\|CONTENT\|WRITER&keyword=&sort=latest\|views&page=&size=` | 공개 | 목록 (검색 대상은 enum 화이트리스트, `views` = 많이 본 순) |
| GET | `/api/boards/{id}` | 공개 | 상세 + 조회수 (규칙은 아래 "조회수" 절) |
| POST | `/api/boards` | 🔒 | `{ title(1~100), content(1~5000) }` → 201 `{ id }` |
| PUT · DELETE | `/api/boards/{id}` | 작성자 | 타인이면 403 (관리자 삭제는 `/api/admin/boards/{id}`) |
| GET · POST | `/api/boards/{id}/comments` | 조회 공개 · 등록 🔒 | `{ content(1~500) }` → 201 `Comment` |
| DELETE | `/api/comments/{commentId}` | 작성자·관리자 | |

`Board` : `boardId, userId, userName, title, content, hit, engagedHit, commentCount, createdAt, updatedAt` · `Comment` : `commentId, boardId, userId, userName, content, createdAt`

## QnA 게시판 (F115)

| Method | URL | 권한 | 설명 |
|---|---|---|---|
| GET | `/api/qna?key=title\|content\|writer&word=&status=WAITING\|ANSWERED&sort=latest\|views&page=&size=` | 공개 | 목록. 비밀 질문은 작성자 외에게 제목이 "비밀 질문이에요"로 가려진다 |
| GET | `/api/qna/{id}` | 공개 (비밀글은 작성자만) | 상세 + `answers`. 비밀글을 타인이 열면 403, 없으면 404 |
| POST | `/api/qna` | 🔒 | `{ title(1~100), content(1~3000), secret }` → 201 `{ qnaId }` |
| PUT | `/api/qna/{id}` | 작성자, 답변 전 | 답변이 달렸으면 409 "답변이 달린 질문은 수정할 수 없어요." |
| DELETE | `/api/qna/{id}` | 작성자 | 답변도 함께 삭제 (타인이면 403) |

> 답변 등록·수정·삭제는 사용자 API 에서 **삭제됨** → `/api/admin/qna/**`.

`QnaQuestion` : `qnaId, userId, userName, title, content, isSecret, hit, engagedHit, answerCount, status(WAITING\|ANSWERED), createdAt, updatedAt, answers[]` · `QnaAnswer` : `answerId, qnaId, userId, userName, content, createdAt, updatedAt`

## 공지사항 (F109)

| Method | URL | 권한 | 설명 |
|---|---|---|---|
| GET | `/api/notices?keyword=&page=&size=` | 공개 | 제목+본문 검색, 상단 고정(`pinned`) 먼저 |
| GET | `/api/notices/{id}` | 공개 | 상세 + 조회수 |

> 공지 작성·수정·삭제(`POST · PUT · DELETE /api/notices`)는 사용자 API 에서 **삭제됨** → `/api/admin/notices`.

## 여행 계획 (F104)

| Method | URL | 권한 | 설명 |
|---|---|---|---|
| GET | `/api/plans/me` | 🔒 | 내 계획 요약 `[Plan]` (`itemCount, totalCost, thumbnail` 포함) |
| GET | `/api/plans/public?sort=latest\|views&page=&size=` | 공개 | 공개 계획 목록 (`hit` 포함) |
| GET | `/api/plans/{id}` | 공개 계획이거나 소유자 | `{ plan, regions: [PlanRegion], items: [PlanItem], mine }` — 비공개 타인이면 403. 블록이 저장되지 않은 예전 계획은 같은 Day 안 연속한 같은 지역 장소를 묶어 돌려줌 |
| POST | `/api/plans` | 🔒 | `PlanRequest` → 201 `{ planId }` |
| PUT | `/api/plans/{id}` | 소유자 | 계획 + 장소 전체 교체 (트랜잭션) |
| DELETE | `/api/plans/{id}` | 소유자 | 장소는 CASCADE |
| POST | `/api/plans/{id}/items` | 소유자 | `{ attractionNo }` 마지막 Day 의 마지막 블록이 같은 지역이면 그 끝에, 아니면 새 블록 (이미 있으면 409) |

```json
// PlanRequest — JSON 키는 isPublic (원시 boolean 이 아니라 래퍼 Boolean 으로 둔 이유)
{ "title":"서울 3일 여행", "startDate":"2026-12-20", "endDate":"2026-12-22", "budget":300000, "memo":"…", "isPublic":true,
  "defaultMode":"TRANSIT", "autoWalk":true, "dayStart":"09:00",
  "regions":[ { "dayNo":1, "sidoCode":1, "gugunCode":null, "mode":null } ],
  "items":[ { "dayNo":1, "regionIdx":0, "attractionNo":56664, "visitTime":"09:00", "cost":3000, "memo":"한복 대여",
              "pinned":false, "legMode":null } ] }
```

검증 : 제목 1~100자 · 도착일 ≥ 출발일 · 기간 ≤ 30일 · 장소 ≤ 100개 · 블록 ≤ 60개 · `dayNo` ≤ 일수 · 존재하는 관광지 · `seq` 는 서버가 Day 별로 1부터 다시 매김.
지역 블록 : 이동 수단은 `CAR|TRANSIT|WALK`(블록·구간은 `null` = 상속) · 장소의 `regionIdx` 는 같은 Day 블록 · **장소의 실제 지역 = 블록 지역** (특별·광역시·세종 시도코드 1~8 은 시 단위로 `gugunCode` 를 버림, 도는 시·군 단위) · `regions` 가 비면 서버가 자동으로 묶음 (예전 클라이언트 호환).
`Plan` 요약 : `planId, userId, userName, title, startDate, endDate, budget, memo, isPublic, hit, engagedHit, itemCount, totalCost, thumbnail, createdAt, updatedAt` · 상세를 열면 조회수를 센다(비공개 403 이면 안 셈)

`PlanRegion` : `regionId, dayNo, seq, sidoCode, gugunCode, mode, name`(시 단위는 시도 이름, 시·군 단위는 구군 이름)

`PlanItem` : `itemId, planId, dayNo, seq, regionIdx, attractionNo, visitTime(도착 고정), stayMinutes(머무는 분, null = 유형별 기본), cost, memo, pinned, legMode` + 조인(`title, firstImage1, latitude, longitude, contentTypeId, areaCode, siGunGuCode, sidoName, gugunName`)

## 길 최적화 (로드맵 2)

| Method | URL | 권한 | 설명 |
|---|---|---|---|
| POST | `/api/routes/legs` | 🔒 | `{ legs:[{ from:{lat,lng}, to:{lat,lng}, mode }] }` (40개까지) → `{ legs:[RouteLeg], live }` |
| POST | `/api/routes/options` | 🔒 | `{ from:{lat,lng}, to:{lat,lng}, mode }` → `{ options:[RouteOption], live }` 한 구간의 경로 후보 (이동 방법 고르기) |
| POST | `/api/routes/optimize` | 🔒 | `{ mode, autoWalk, stops:[{ lat, lng, pinned, visitTime }] }` → `{ order, beforeMin, afterMin, exact }` |

- `RouteLeg` : `mode, minutes, meters, fare(대중교통 요금·자동차 통행료, 없으면 null), path([[위도, 경도]…], 200점까지), estimated`
- `KAKAO_REST_KEY` 가 없으면 `live=false`, 모두 직선거리 추정값. 키가 있어도 카카오 호출이 실패하거나 경로가 없으면 그 구간만 추정값.
  대중교통 경로가 없는 3km 이내 구간은 도보 경로로 다시 찾는다. 결과는 구간(수단 + 좌표 5자리)별로 하루 캐시.
- `RouteOption` : `mode, label(지하철·버스·버스+지하철 / 추천·최단 시간·최단 거리 / 넓은 길 우선·최단 경로·편안한 길), minutes, meters, fare, taxiFare, transfers, walkMinutes, steps:[{ type: WALKING|SUBWAY|BUS, name, from, to, minutes, meters, stops }], path, estimated`
  — 대중교통은 한 번 호출로 받은 경로 시간순 10개, 자동차·도보는 3가지 기준(같은 결과는 하나). 구간·수단별 하루 캐시, 키가 없거나 실패하면 추정 하나
- 최적화 : 첫 장소·`pinned`·좌표 없는 장소는 제자리, `visitTime` 이 있는 장소끼리는 시각 순서 유지. 비용은 추정 이동 시간(카카오 호출 없음), 12곳 이하는 정확해.
- 400 : 이동 수단이 `CAR|TRANSIT|WALK` 가 아님, 좌표가 국내 범위 밖, 구간 40개 초과

## 도시 간 교통편 (로드맵 2 ④, TAGO)

| Method | URL | 권한 | 설명 |
|---|---|---|---|
| GET | `/api/transit/stations?mode=&sidoCode=&region=&sido=` | 🔒 | 블록 지역에 맞는 역·터미널·공항 추천 → `{ stations:[{ id, name, city, recommended }], live }` (30곳까지) |
| GET | `/api/transit/stations?mode=&q=` | 🔒 | 이름 검색 |
| GET | `/api/transit/locate?mode=&name=&lat=&lng=` | 🔒 | 역·터미널·공항 좌표 (공항 15곳은 내장 좌표, 역·터미널은 카카오 키워드 검색 블록 주변 20km 먼저·실패하면 한 번 더) → `{ found, placeName, lat, lng }` — 카카오 키가 없거나 못 찾으면 `found:false` |
| GET | `/api/transit/timetable?mode=&from=&to=&date=YYYY-MM-DD&fromName=&toName=` | 🔒 | 그날 운행편(출발 시각순) → `{ options:[{ mode, carrier, vehicleNo, depName, arrName, depTime, arrTime, minutes, fare }], notice, live }` |

- `mode` : `TRAIN`(열차) · `EXPRESS`(고속버스) · `INTERCITY`(시외버스) · `AIR`(국내항공). 역 목록은 하루, 시간표는 10분 캐시.
- `notice` : 키 없음(`live=false`) · 지난 날짜 · **시외버스는 오늘만** · 운행편 없음. TAGO 시외버스 터미널은 전라·경상 위주(서울·경기·강원·충청은 거의 없음).
- 시간표는 참고용 (좌석·예매 없음). 400 : 수단·역 ID(영숫자 30자) 오류.
- 계획 저장 `PlanRequest.transits` : `[{ toRegionIdx, mode(+CAR·TRANSIT), fromKey, toKey, fromId, fromName, toId, toName, carrier, vehicleNo, depTime, arrTime, minutes, fare }]`
  + 역 좌표 `fromLat, fromLng, toLat, toLng`(역까지 가는 길) — 도착 블록(첫 블록 제외)마다 하나, 조회 응답 `transits` 도 같은 모양. 목록의 `totalCost` 에 교통비가 더해진다.

## 핫플레이스 (F105)

| Method | URL | 권한 | 설명 |
|---|---|---|---|
| GET | `/api/hotplaces?contentTypeId=&sidoCode=&sort=latest\|popular\|views&page=&size=` | 공개 | 목록 (로그인하면 `liked` 포함, `popular` = 좋아요순, `views` = 많이 본 순, `hit` 포함) |
| GET | `/api/hotplaces/{id}` | 공개 | 상세 |
| GET | `/api/hotplaces/{id}/nearby?size=3` | 공개 | 근처 관광지 |
| POST | `/api/hotplaces` | 🔒 | multipart : `image`(필수) + 폼 필드 `title, contentTypeId, visitDate, description, latitude, longitude, address` → 201 `{ hotplaceId }` |
| PUT | `/api/hotplaces/{id}` | 작성자 | multipart (image 선택 — 새 사진이면 이전 파일 삭제) |
| DELETE | `/api/hotplaces/{id}` | 작성자·관리자 | 사진 파일도 삭제 |
| POST · DELETE | `/api/hotplaces/{id}/like` | 🔒 | `{ liked, likeCount }` (두 번 눌러도 중복 증가 없음) |

업로드 규칙 : jpg·jpeg·png·webp·gif, 5MB 이하(초과 413), 확장자 + Content-Type + 파일 앞부분(매직 바이트) 모두 확인(위반 400), 저장 경로 `${UPLOAD_DIR}/hotplaces/yyyy/MM/{uuid}.{ext}` → `/uploads/**` 로 노출. 위치는 대한민국 범위(위도 33~39, 경도 124~132), 다녀온 날은 오늘까지.

## 관광 뉴스 (F106)

| Method | URL | 권한 | 설명 |
|---|---|---|---|
| GET | `/api/news?sidoCode=&keyword=&page=&size=` | 공개 | 목록 (`published_at` 최신순) |
| POST | `/api/admin/news/crawl` | 🔐 | 지금 수집 → `{ inserted }` (수집 중이면 409). 관리자 화면 "뉴스 수집" 에서만 쓴다 |

Google 뉴스 RSS 를 6시간마다 수집 (일반 키워드 3개 + 17개 시도, 요청 간 1초), `link_hash` 로 중복 방지, 90일 지난 기사는 매일 03:30 삭제.

## 전기차 충전소 (F114)

| Method | URL | 설명 |
|---|---|---|
| GET | `/api/ev-chargers?lat=&lng=&radiusKm=3` | 반경(1~20km) 충전소 → `{ mock, stations: [{ statId, statNm, addr, lat, lng, useTime, busiNm, total, available, charging, broken, fast, distanceKm, state: "ok"\|"use"\|"off" }], notice }` — 키가 있으면 시도별 마지막 실제 데이터를 바로 돌려주고 5분이 지났으면 뒤에서 새로 받음. 처음 받는 시도는 8초까지 기다리고, 늦거나 실패하면 샘플(`mock: true`) + `notice` 안내 |

시도별 데이터를 5분 캐시. API 키(`DATA_GO_KR_KEY`)가 없거나 `ENJOYTRIP_MOCK=true` 면 `resources/sample/ev-sample.json` 샘플(`mock:true`).

## 조회수 (2단계, 유튜브식 2단계 집계)

| 무엇 | 언제 오르나 |
|---|---|
| `hit` (공개 조회수) | 게시판·공지·QnA·핫플·여행 계획 **상세 API 가 정상 응답할 때** 서버가 자동으로 센다. 403·404 면 안 셈 |
| `engagedHit` (참여 조회수) | 프런트가 화면을 보이는 상태로 10초 이상 본 뒤 `POST /api/views/{target}/{id}/engaged` → 204. 최근 30분 안의 조회 기록 하나당 1회 |

- `target` : `boards`, `notices`, `qna`, `hotplaces`, `plans` (그 밖은 404)
- 같은 시청자(로그인 = 회원 ID, 비로그인 = 세션) + 같은 대상 + 같은 30분 구간(:00·:30 시작)은 1회 — `view_logs` UNIQUE + `INSERT IGNORE`
- 세지 않는 요청 : User-Agent 없음 또는 봇·크롤러·스크립트(`bot`, `crawl`, `spider`, `curl`, `wget`, `python`, `java/` 등), `Sec-Purpose: prefetch`, **`X-No-View: 1`** (프런트가 홈 미리보기·수정 폼에서 붙임)
- 작성자 본인 조회도 센다. 응답의 `hit` 는 이번 조회를 반영한 값
- 많이 본 순(`sort=views`) = `engaged_hit DESC, hit DESC, id DESC`

## 관리자 (3단계 — 관리자 분리)

관리자는 사용자와 **별도 입구(`/admin/login`)·별도 세션 키(`loginAdmin`)** 를 쓴다. 같은 브라우저에서 사용자 로그인(`loginMember`)과 섞이지 않고, 사용자 세션으로 `/api/admin/**` 를 부르면 401 이다. `/api/admin/auth/login` 외에는 모두 관리자 세션이 필요하다 (없으면 401 `{ "message": "관리자 로그인이 필요해요." }`). 관리자 쓰기 작업은 `admin_logs`(관리 기록)에 1행씩 남는다.

### 관리자 인증 `/api/admin/auth`

| Method | URL | 설명 |
|---|---|---|
| POST | `/api/admin/auth/login` | `{ userId, userPw }` → `Member`. 없는 아이디·틀린 비밀번호·일반 회원 모두 401 "아이디 또는 비밀번호가 맞지 않아요." |
| POST | `/api/admin/auth/logout` | 관리자 세션 키만 지운다 (사용자 로그인은 그대로) |
| GET | `/api/admin/auth/me` | 현재 관리자 `Member` (없으면 401) |
| PUT | `/api/admin/auth/password` | `{ currentPassword, newPassword }` — 현재 비밀번호가 맞아야 바뀐다 |

### 대시보드

| Method | URL | 설명 |
|---|---|---|
| GET 🔐 | `/api/admin/stats` | `{ members, plans, hotplaces, boards, news, lastCrawledAt }` |
| GET 🔐 | `/api/admin/logs?limit=10` | 최근 관리 기록 `[{ logId, adminId, action, targetType, targetId, summary, createdAt }]` |

### 공지 관리

| Method | URL | 설명 |
|---|---|---|
| GET 🔐 | `/api/admin/notices?keyword=&page=&size=` | 목록 (사용자 목록과 같은 모양, 고정 공지 먼저) |
| GET 🔐 | `/api/admin/notices/{id}` | 상세 (조회수에 세지 않음) |
| POST 🔐 | `/api/admin/notices` | `{ title(1~100), content(1~5000), pinned }` → 201 `{ id }` |
| PUT · DELETE 🔐 | `/api/admin/notices/{id}` | 수정 · 삭제 |

### QnA 답변

| Method | URL | 설명 |
|---|---|---|
| GET 🔐 | `/api/admin/qna?answered=&key=title\|content\|writer&word=&page=&size=` | 목록. `answered` 없으면 전체(답변 대기가 먼저), `false` 미답변만, `true` 답변 완료만. **비밀 질문 제목도 가리지 않는다** |
| GET 🔐 | `/api/admin/qna/{id}` | 상세 + `answers` (비밀글도, 조회수에 세지 않음) |
| POST 🔐 | `/api/admin/qna/{id}/answers` | `{ content(1~3000) }` → 201 `{ answerId }` |
| PUT · DELETE 🔐 | `/api/admin/qna/answers/{answerId}` | 답변 수정 · 삭제 |
| DELETE 🔐 | `/api/admin/qna/{id}` | 질문 삭제 (답변도 함께) |

### 콘텐츠 관리

| Method | URL | 설명 |
|---|---|---|
| GET 🔐 | `/api/admin/contents?type=board\|comment\|hotplace\|qna&keyword=&page=&size=` | 공통 행 목록 `{ items: [{ id, title, userId, createdAt, parentId }], total, page, size, totalPages }`. 댓글은 `title` 이 내용 앞 50자, `parentId` 가 게시글 번호. `type` 이 그 밖이면 400 |
| DELETE 🔐 | `/api/admin/boards/{id}` · `/api/admin/comments/{id}` · `/api/admin/hotplaces/{id}` | 소유자와 관계없이 삭제 (핫플은 사진 파일도 정리) |

### 관리자 계정

| Method | URL | 설명 |
|---|---|---|
| GET 🔐 | `/api/admin/accounts` | `role=ADMIN` 목록 `[{ userId, userName, email, joinDate, createdBy }]`. `createdBy` 는 `admin_logs` 에서 찾으며 SQL 로 만든 초기 계정은 `null` |
| POST 🔐 | `/api/admin/accounts` | `{ userId, userName, email, tempPassword }` → 201 `{ message, userId }`. 아이디 중복·형식은 회원가입과 같은 규칙 (실패 400/409). 삭제·비활성은 아직 없음 |

### 뉴스 · 관광지

| Method | URL | 설명 |
|---|---|---|
| POST 🔐 | `/api/admin/news/crawl` | 지금 수집 → `{ inserted }` (수집 중이면 409) |
| POST 🔐 | `/api/admin/attractions` | 관광지 등록 `{ title, contentTypeId, areaCode, siGunGuCode?, latitude, longitude, addr1?, addr2?, tel?, homepage?, firstImage1?, overview? }` → 201 `{ no }` |
| PUT · DELETE 🔐 | `/api/admin/attractions/{no}` | 수정 · 삭제 (여행 계획에 담긴 관광지는 409) |
| POST 🔐 | `/api/admin/attractions/image` | multipart `image` → `{ url }` |

관리 기록 `action` 값 : `NOTICE_CREATE/UPDATE/DELETE`, `ANSWER_CREATE/UPDATE/DELETE`, `BOARD_DELETE`, `COMMENT_DELETE`, `HOTPLACE_DELETE`, `QNA_DELETE`, `ATTRACTION_CREATE/UPDATE/DELETE`, `NEWS_CRAWL`, `ACCOUNT_CREATE`, `PASSWORD_CHANGE`.

### 사용자 API 에서 사라진 관리자 기능 (3단계)

| 예전 | 지금 |
|---|---|
| `POST · PUT · DELETE /api/notices[/{id}]` | **삭제됨** → `/api/admin/notices` |
| `POST /api/qna/{id}/answers`, `PUT · DELETE /api/qna/answers/{answerId}` | **삭제됨** → `/api/admin/qna/**` |
| 사용자 API 의 삭제(게시글·댓글·핫플·QnA 질문)를 관리자가 대신 하기 | **불가** — 본인 것만. 관리자는 `/api/admin/boards`·`comments`·`hotplaces`·`qna` 사용 |
| 비밀 질문을 관리자가 `/api/qna/{id}` 로 열기 | **불가** — 작성자만. 관리자는 `/api/admin/qna/{id}` |
| 관리자 계정으로 `/api/auth/login` | 401 (같은 "아이디 또는 비밀번호가 맞지 않아요." 메시지) |

## AI 여행 도우미 2.0 (6단계 — 대화·일정 초안)

대화 에이전트가 Tool 11개(관광지·주변·날씨·충전소·뉴스·내 정보·내 계획·핫플·후기·뉴스 이슈·일정 초안)를 골라 쓰고, 일정 요청이면 **일정 초안**을 만든다. 로그인 회원의 대화는 DB(`ai_*` 테이블)에, 비회원 대화는 세션 메모리에 둔다. 로그인하면 세션의 비회원 대화가 회원 대화로 옮겨진다. 컨트롤러 : `controller/api/AiChatRestController`.

| Method | URL | 요청 → 응답 |
|---|---|---|
| POST | `/api/ai/chat/stream` | `{ conversationId?, message }` → **SSE** (`text/event-stream`). 아래 이벤트 표 참고. 로그인 선택 |
| GET 🔒 | `/api/ai/conversations` | 내 대화 목록 `[{ conversationId, userId, title, createdAt, updatedAt }]` (최근 수정 순). `title` 은 첫 사용자 메시지 앞 30자 |
| GET 🔒 | `/api/ai/conversations/{id}` | `{ conversation, messages: [{ messageId, conversationId, role(USER\|ASSISTANT), content, draftId, createdAt }], drafts: [ItineraryDraft] }` |
| DELETE 🔒 | `/api/ai/conversations/{id}` | `{ message: "대화를 지웠어요." }`. 메시지·초안도 함께 삭제 |
| GET | `/api/ai/drafts/{id}` | `ItineraryDraft`. 로그인이면 내 대화의 초안, 비로그인이면 세션의 초안 |

대화·초안 조회·삭제에서 **남의 대화이거나 없는 id 는 같은 403** 이다 (존재 여부를 알려 주지 않음).

**스트림 요청 규칙** : `message` 필수, 500자 이하 (400) · 세션당 분당 10회 (429) · 대화 소유가 아니면 403 · 동시 처리 한도를 넘으면 503. 이 오류들은 스트림을 열기 전에 보통의 JSON(`{ message }`)으로 온다. `conversationId` 가 없으면 새 대화. 스트림은 90초가 지나면 끊긴다. AI 키가 없으면 안내 문구를 `answer` 로 보내고 `done` 으로 끝난다.

| 이벤트 | data (JSON) | 설명 |
|---|---|---|
| `conversation` | `{ id, title }` | 새 대화일 때 맨 처음 1회 |
| `step` | `{ text }` | 진행 단계 문구 (여러 번) |
| `draft` | `ItineraryDraft` | 일정 초안을 만들었을 때 `answer` 앞에 1회 |
| `answer` | `{ text }` | 최종 답변 |
| `done` | `{}` | 정상 종료 |
| `error` | `{ message }` | 처리 중 오류 (스트림 시작 뒤) |

`ItineraryDraft` : `draftId, conversationId, title, region { sidoCode, gugunCode, name }, startDate, endDate, people, assumptions[], mode("AI"\|"SIMPLE"), days[], issues[], warnings[], createdAt`
- `days[]` : `{ dayNo, date, weather { summary, icon }, items[] }` · `items[]` : `{ seq, attractionNo, name, contentType, time, stayMin, reason, indoorAlt { attractionNo, name } }`
- `issues[]` : `{ kind(AVOID\|RECOMMEND), target, reason, source { type(NEWS\|WEATHER), newsId, link, title } }` — 피할 곳·추천은 근거(뉴스·날씨)가 있을 때만 붙는다
- `mode=SIMPLE` 은 간단 모드(시드 기준 가까운 3곳·구군 내 음식점)

### 관리·시연용 (12회차, 그대로 유지)

| Method | URL | 설명 |
|---|---|---|
| POST | `/api/ai/chat` | 단일 Tool·AI 자동·플래너 모드 한 번에 응답 (`AiRestController`). 새 화면은 쓰지 않는다 |
| GET | `/api/ai/tools` | Tool 목록 `[{ key, name, description }]` (현재 11개 메서드) |
| GET | `/api/ai/status` | `{ aiAvailable, model }` |

## 입력 규칙

- 아이디 : 영문 소문자·숫자 4~20자 · 비밀번호 : 8자 이상, SHA-256 해시로 저장 (`PasswordUtil`, MySQL `SHA2(pw, 256)` 과 같은 값)
- 이메일 : (email_id, email_domain) 조합이 유일
- 외부 API 키 : 환경변수 `OPENWEATHER_KEY`, `DATA_GO_KR_KEY` (서버에서만 사용, 클라이언트에 노출하지 않음)
