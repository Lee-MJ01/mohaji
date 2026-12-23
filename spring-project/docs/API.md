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
| `/plans` 🔒, `/plans/new`, `/plans/{id}/edit` 🔒, `/plans/{id}` | plan/list·editor·view | 여행 계획 (F104) — 보기는 공개 계획이면 누구나. 새 계획은 비로그인도 작성(브라우저 보관), 저장 때 로그인 |
| `/hotplaces`, `/hotplaces/{id}`, `/hotplaces/new` 🔒, `/hotplaces/{id}/edit` 🔒 | hotplace/* | 핫플레이스 (F105) |
| `/boards`, `/boards/{id}`, `/boards/new` 🔒, `/boards/{id}/edit` 🔒 | board/* | 공유게시판 (F110) |
| `/notices`, `/notices/{id}` | notice/* | 공지사항 (F109) — 쓰기·수정·삭제는 관리자 화면 |
| `/news` | news/list.html | 관광 뉴스 (F106) |
| `/chargers` | charger/list.html | 전기차 충전소 (F114) |
| `/members/join` · `login` · `find-id` · `find-pw` · `mypage` 🔒 · `modify` 🔒 | member/* | 회원 (F107, F108) |
| `/rooms` 🔒, `/rooms/join/{token}`, `/rooms/{id}` 🔒 | `index.html` (SPA) | 여행방 (F119) — 방 목록·초대 링크 들어가기·방 안. Spring 이 `/rooms`, `/rooms/**` 를 SPA 로 포워딩 |
| `/admin/login`, `/admin`, `/admin/notices`, `/admin/qna`, `/admin/contents`, `/admin/attractions`, `/admin/news`, `/admin/accounts` … | `admin.html` (별도 SPA) | 관리자 화면 — 사용자 화면과 다른 빌드 엔트리. Spring 이 `/admin`, `/admin/**` 를 `admin.html` 로 포워딩 |

## 코드

| Method | URL | 응답 |
|---|---|---|
| GET | `/api/regions/sidos` | `[{ sidoCode, sidoName, attractionCount }]` |
| GET | `/api/regions/sidos/{sidoCode}/guguns` | `[{ sidoCode, gugunCode, gugunName }]` |
| GET | `/api/regions/popular?days=30&limit=6` | `[{ sidoCode, name, rank, score, total, counts: { plan, ai, search, view }, sample }]` |
| GET | `/api/content-types` | `[{ contentTypeId, contentTypeName }]` |
| GET | `/api/config/public` | `{ kakaoJsKey }` — 브라우저 공개 설정(환경 변수 `KAKAO_JS_KEY`가 없으면 `null`, 비밀 REST 키 제외) |

인기 지역의 `days`는 7~90일, `limit`은 3~12개 범위로 보정한다. `total`은 기록 건수에 아래 가중치를 곱한 합이다. 합계 내림차순이며, 같으면 시도 코드가 작은 곳이 먼저다. `score`는 1위의 합계를 100으로 놓고 반올림한 값이다. 응답은 5분간 캐시한다.

| 기록 | 가중치 | 집계 시점 |
|---|---:|---|
| PLAN | 3 | 계획을 새로 저장할 때, 같은 시도는 계획당 한 번 |
| AI | 3 | 회원·비회원의 AI 일정 초안이 만들어졌을 때 |
| SEARCH | 1 | 시도를 지정한 관광지 검색의 첫 페이지 |
| VIEW | 1 | 관광지 상세를 볼 때 |

검색·상세 조회는 회원 또는 비회원 세션별로 같은 시도와 기록 종류를 30분에 한 번 센다. 목록이 모자라면 서울, 부산, 제주, 강원, 경북, 전남 순으로 아직 나오지 않은 지역을 덧붙인다. 보충 항목은 `sample:true`이고 점수와 건수는 0이다.

## 공통 응답

`/api/**`의 쓰기 요청에서 브라우저가 교차 출처를 표시하면 403 `{ message }`를 반환한다. 개발 환경에서 `Sec-Fetch-Site`가 없는 요청은 `http://localhost:5173`도 허용한다. 등록되지 않은 화면 주소를 HTML로 요청하면 사용자 SPA의 404 화면을 HTTP 404로 전달한다.

공개 사용자 API의 `Plan`, `Board`, `Comment`, `Hotplace`, `Notice`, `QnaQuestion`, `QnaAnswer`는 작성자 본인에게만 `userId`를 내려 준다. 타인 또는 비로그인에게는 `userId: null`이다. 관리자 API의 아이디는 유지한다.

## 관광지 (F101 ~ F103, F111 ~ F113)

| Method | URL | 설명 |
|---|---|---|
| GET | `/api/attractions?sidoCode=&gugunCode=&contentTypeId=&keyword=&sort=popular\|name\|distance\|relevance&preferredSidoCode=&nearLat=&nearLng=&minLat=&maxLat=&minLng=&maxLng=&page=1&size=12` | 조건 검색 → `{ items, total, page, size }` (size ≤ 50). 항목에는 관광공사 `contentId`가 포함된다. `popular`는 인기순, `name`은 가나다순, `distance`는 `nearLat`·`nearLng` 기준 거리순이다. 키워드가 있는 `relevance`는 `preferredSidoCode` 일치, 이름 정확 일치, 관광지 유형을 우선하며 검색 범위는 기존 필터로 정한다. |
| GET | `/api/attractions/map-points?minLat=&maxLat=&minLng=&maxLng=&contentTypeId=&keyword=` | 지도 범위 조회 → `{ items: [{ no, title, lat, lng, contentTypeId, image }], total, truncated, tooWide }`. 범위 값 4개는 필수다. 유효하지 않으면 400, 위도·경도 중 한 폭이라도 3도를 넘으면 `tooWide:true`, `total:null`, 빈 목록을 반환한다. `total`은 범위 안에서 유형·키워드에 맞는 전체 건수다. 500건을 넘으면 지도 점은 사진과 계획에 담긴 횟수를 기준으로 상위 500건을 반환하고 `truncated:true`를 표시한다. |
| GET | `/api/attractions/review-summary?nos=1,2,3` | 여러 장소의 후기 요약(최대 100곳, 지도 팝업·목록 카드용) → `{ "장소번호": { count, avg } }`. 후기(장소를 태그한 글)가 있는 장소만 담김, `avg` 는 별점 남긴 글이 없으면 `null`(소수 첫째 자리) |
| GET | `/api/attractions/{no}/reviews?page=1&size=5` | 장소 후기 → `{ count, ratedCount, avgRating, distribution: { "1".."5" }, items: [{ boardId, title, excerpt(100자), rating, writerName, createdAt, commentCount, hit }], page, size, totalPages }`. 이 장소를 태그한 게시글을 최신순으로(size ≤ 20), `avgRating` 은 별점 남긴 글만. 없는 장소는 404 |
| GET | `/api/attractions/{no}` | 상세 → `Attraction` (없으면 404) |
| GET | `/api/attractions/random?size=6` | 메인 추천 (사진 있는 곳 무작위) |
| GET | `/api/attractions/{no}/photos` | F112 추천 사진 → `[{ url, source: "TOUR_API"\|"HOTPLACE", title, hotplaceId }]` (대표 사진 + 반경 3km 회원 핫플 + 키가 있으면 관광공사 사진) |
| GET | `/api/attractions/{no}/nearby?type=attraction\|hotplace&size=6` | 반경 5km 근처 관광지 / 핫플 (`distanceKm` 포함, 거리순) |
| GET | `/api/attractions/{no}/hours` | F4·D6 영업시간·휴무일·브레이크타임 → `{ attractionNo, openHours, restDate, breakTime, closedDays: ["MON", …], available }`. 관광공사 `detailIntro2` DB 캐시(`attraction_hours`) 우선, 키·권한 없거나 실패하면 경고 없이 `available:false` 반환 |
| GET | `/api/attractions/hours?nos=1,2,3` | F4·D6 계획 편집기·보기용 일괄 조회(최대 50건) → `{ items: { [no]: AttractionHours } }` (정보가 있는 항목만 포함) |
| GET | `/api/weather?lat=&lng=` | F111 5일 일별 날씨 → `{ available, message, days: [{ date, min, max, pop, icon, description }] }`. 키가 없으면 `available:false` + 안내 문구 (`ENJOYTRIP_MOCK=true` 면 샘플, `message:"샘플 데이터"`). 위도 32~40·경도 123~133을 벗어나면 400. IP당 분당 60회 또는 외부 호출 전체 하루 900회를 넘으면 429 |
| GET | `/api/sun?lat=&lng=&date=2026-12-22` | F113 일출·일몰 계산 → `{ sunrise:"07:44", sunset:"17:18", dayLengthMinutes:573 }` (date 생략 시 오늘) |

관광지 인기 정렬과 지도 점의 계획 사용량에는 공개 개인 계획만 집계한다.

지도 범위는 `minLat`·`maxLat`·`minLng`·`maxLng`가 모두 유효하고 위도·경도 차가 각각 6도 이하일 때 목록과 전체 개수에 적용한다. 시도·구군도 주면 두 조건을 함께 적용한다. 범위가 더 크거나 일부 값이 빠졌으면 나머지 검색 조건으로 찾는다.

`Attraction` : `no, contentId, title, contentTypeId, contentTypeName, areaCode, siGunGuCode, sidoName, gugunName, firstImage1, firstImage2, latitude, longitude, tel, addr1, addr2, homepage, overview, distanceKm(근처 조회 시)`

## 회원 (F107) · 로그인 (F108)

| Method | URL | 요청 | 응답 |
|---|---|---|---|
| GET | `/api/members/exists?userId=` | | `{ exists }` |
| POST | `/api/members` | `{ userId, userPw, userName, emailId, emailDomain, sidoCode?, gugunCode?, agreedTerms: true }` | 201. 중복 409, 동의가 없으면 400 `{ message: "이용약관과 개인정보 처리방침에 동의해 주세요." }` |
| GET 🔒 | `/api/members/me` | | `Member` |
| GET 🔒 | `/api/members/me/stats` | | `{ plans, hotplaces, boards }` (마이페이지 태그) |
| PUT 🔒 | `/api/members/me` | `{ userName, emailId, emailDomain, sidoCode?, gugunCode?, userPw?, currentPw? }` — `userPw`(새 비밀번호)를 보내거나 이메일을 바꾸면 `currentPw`(현재 비밀번호)가 필수. 없거나 틀리면 400 `{ message: "현재 비밀번호가 맞지 않아요." }` | `Member`. 비밀번호가 바뀌면 현재 세션을 제외한 이 회원의 세션과 해당 여행방 연결이 종료된다. |
| DELETE 🔒 | `/api/members/me` | | 200 (핫플 사진 파일도 삭제, 이 회원의 모든 로그인 세션과 여행방 연결 종료) |
| POST | `/api/auth/login` | `{ userId, userPw }` | `Member` (틀리면 401). 세션의 비로그인 AI 대화·초안을 계정으로 이전한다. |
| POST | `/api/auth/logout` | | `{ message }`. 세션의 비로그인 AI 대화·초안도 지운다. |
| GET | `/api/auth/me` | | 로그인 회원 (비로그인 401) |
| GET | `/api/auth/session` | | 로그인 회원 200 · 비로그인 204(본문 없음) |
| POST | `/api/members/find-id` | `{ userName, emailId, emailDomain }` | `{ userId }` (일부 가림). 일치하지 않으면 404 |
| POST | `/api/members/find-pw` | 본문 선택 | 503 `{ message: "지금은 비밀번호 찾기를 제공하지 않아요. 로그인한 상태에서는 마이페이지에서 바꿀 수 있어요." }` |

회원가입과 새 비밀번호는 8자 이상, UTF-8 기준 72바이트 이하를 받는다. 사용자·관리자 로그인에 같은 제한을 적용한다. IP와 아이디 조합에서 5회, 한 IP에서 30회 실패하면 각각 10분간 429 `{ message: "로그인 시도가 많아요. 10분 뒤에 다시 시도해 주세요." }`를 준다. 가입·중복 확인·아이디 찾기는 세 API 합산으로 IP당 분당 20회까지 허용한다.

`Member` : `userId, userName, emailId, emailDomain, sidoCode, gugunCode, sidoName, gugunName, joinDate, role`

## 공유게시판 (F110)

| Method | URL | 권한 | 설명 |
|---|---|---|---|
| GET | `/api/boards?field=TITLE\|CONTENT\|WRITER&keyword=&sort=latest\|views&mine=true&attractionNo=&page=&size=` | 공개 | 목록 (검색 대상은 enum 화이트리스트, `views` = 많이 본 순, `mine=true` 는 로그인 사용자의 글만 조회, `attractionNo` 는 그 장소를 태그한 후기 글만). 항목에 `rating`(별점)·`placeCount`(태그 수) 포함 |
| GET | `/api/boards/{id}` | 공개 | 상세 + 조회수 (규칙은 아래 "조회수" 절). 장소 후기면 `places: [{ no, title, image }]` 와 `rating` 포함 |
| POST | `/api/boards` | 🔒 | `{ title(1~100), content(1~5000), attractionNos?: [번호](최대 5, 실제 있는 관광지), rating?: 1~5 }` → 201 `{ id }`. 장소 태그가 없으면 `rating` 은 버린다. 6곳 이상·없는 장소·범위 밖 별점은 400 |
| PUT · DELETE | `/api/boards/{id}` | 작성자 | 타인이면 403 (관리자 삭제는 `/api/admin/boards/{id}`). PUT 은 `attractionNos` 를 보내면 태그를 통째로 바꾸고 별점도 함께 바꾼다(빈 배열 = 태그 모두 제거), 안 보내면(`null`) 태그·별점을 그대로 둔다 |
| GET · POST | `/api/boards/{id}/comments` | 조회 공개 · 등록 🔒 | `{ content(1~500) }` → 201 `Comment` |
| PUT · DELETE | `/api/comments/{commentId}` | 작성자 | 댓글 수정(`{ content(1~500) }` → `Comment`) · 삭제 |

`Board` : `boardId, userId, userName, title, content, hit, engagedHit, commentCount, createdAt, updatedAt` · `Comment` : `commentId, boardId, userId, userName, content, createdAt`

## QnA 게시판 (F115)

| Method | URL | 권한 | 설명 |
|---|---|---|---|
| GET | `/api/qna?key=title\|content\|writer&word=&status=WAITING\|ANSWERED&sort=latest\|views&page=&size=` | 공개 | 목록. 검색어가 없으면 남의 비밀 질문의 제목은 "비밀 질문이에요", 작성자 이름은 "비공개"로 표시한다. 검색어가 있으면 남의 비밀 질문은 검색 결과와 `total`에서 제외한다. 관리자 목록에는 기존 검색 규칙을 적용한다. |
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
| GET | `/api/plans/public?sort=latest\|views\|likes&page=&size=` | 공개 | 공개 계획 목록 (`hit`, `likeCount` 포함). `origin`, `returnTo`, `returnMode`, `returnLegMode`, `returnLegChoice`는 생략한다. `likes`는 좋아요 수, 계획 번호 내림차순 |
| GET | `/api/plans/showcase` | 공개 | `{ featured, popular }`. 운영자 추천과 좋아요를 받은 계획을 각각 최대 12개씩. 좋아요 목록은 추천에 없는 계획을 먼저 채우고, 모자라면 추천 계획도 넣는다. |
| GET | `/api/plans/{id}` | 공개 계획이거나 소유자 | `{ plan, regions: [PlanRegion], items: [PlanItem], transits, returnTransit, mine }`. 타인의 비공개 계획과 없는 계획은 모두 404 `{ message: "여행 계획을 찾을 수 없어요." }`. 블록이 저장되지 않은 예전 계획은 같은 Day 안 연속한 같은 지역 장소를 묶어 돌려줌 |
| PUT | `/api/plans/{id}/like` | 🔒 | `{ liked: true, likeCount }`. 한 회원이 여러 번 눌러도 한 표. 내 공개 계획은 400, 비공개 계획과 없는 계획은 404 |
| DELETE | `/api/plans/{id}/like` | 🔒 | `{ liked: false, likeCount }`. 반복 취소 가능, 비공개 계획과 없는 계획은 404 |
| POST | `/api/plans` | 🔒 | `PlanRequest` → 201 `{ planId }` |
| PUT | `/api/plans/{id}` | 소유자 | 계획 + 장소 전체 교체 (트랜잭션) |
| DELETE | `/api/plans/{id}` | 소유자 | 장소는 CASCADE |
| POST | `/api/plans/{id}/copy` | 🔒 볼 수 있는 계획(공개 · 내 것) | 계획 복사(가져가기) `{ title? }` → 201 `{ planId }`. 블록·장소·교통편과 고른 경로·머무는 시간·고정까지, ID·uid 는 새로, 비공개. 제목이 비면 "원래 제목 (복사)" |
| POST | `/api/plans/{id}/items` | 소유자 | `{ attractionNo }` 마지막 Day 의 마지막 블록이 같은 지역이면 그 끝에, 아니면 새 블록 (이미 있으면 409) |
| GET | `/api/plans/{id}/checklist` | 소유자 | 개인 계획 준비물 체크리스트 목록 `[PlanChecklistItem]` (여행방 계획안 제외) |
| POST | `/api/plans/{id}/checklist` | 소유자 | `{ title(1~60), category? }` → 201 `PlanChecklistItem` (계획당 최대 100개) |
| POST | `/api/plans/{id}/checklist/batch` | 소유자 | `{ items: [{ title, category? }] }` → 201 `{ added: [PlanChecklistItem], skippedCount }` (중복·빈 항목 제외 후 한 번에 추가) |
| PATCH | `/api/plans/{id}/checklist/{itemId}` | 소유자 | `{ title?, checked? }` → `PlanChecklistItem` |
| DELETE | `/api/plans/{id}/checklist/{itemId}` | 소유자 | `{ message }` |

개인 계획 API는 권한이 없는 비공개 계획과 없는 계획에 같은 404 문구를 사용한다.

`Plan`에 `likeCount`, `featured`, `featuredNote`를 포함한다. 로그인한 사용자의 개인 계획 상세에는 `plan.likedByMe`도 포함한다. 좋아요·추천·예시 목록은 여행방 계획안을 제외한다. 삭제된 계획과 여행방 계획안에는 좋아요 요청 시 404를 반환한다. 복사본은 좋아요 0개와 추천 해제 상태로 시작한다.

예시 계획 카드 필드는 `planId`, `title`, `startDate`, `endDate`, `thumbnail`, `sidoName`, `itemCount`, `likeCount`, `featured`, `featuredNote`다. 운영자 추천은 계획 번호 내림차순이고, 인기 계획은 좋아요 수, 참여 조회수, 계획 번호 내림차순이다.

```json
// PlanRequest — JSON 키는 isPublic (원시 boolean 이 아니라 래퍼 Boolean 으로 둔 이유)
{ "title":"서울 3일 여행", "startDate":"2026-12-20", "endDate":"2026-12-22", "budget":300000, "memo":"…", "isPublic":true,
  "defaultMode":"TRANSIT", "autoWalk":true, "dayStart":"09:00", "dayStarts":["10:00", null],
  "regions":[ { "dayNo":1, "sidoCode":1, "gugunCode":null, "mode":null } ],
  "items":[ { "dayNo":1, "regionIdx":0, "attractionNo":56664, "visitTime":"09:00", "cost":3000, "memo":"한복 대여",
              "pinned":false, "legMode":null } ] }
```

검증 : 제목 1~100자 · 도착일 ≥ 출발일 · 기간 ≤ 30일 · 장소 ≤ 100개 · 블록 ≤ 60개 · `dayNo` ≤ 일수 · 존재하는 관광지 · `seq` 는 서버가 Day 별로 1부터 다시 매김.
지역 블록 : 이동 수단은 `CAR|TRANSIT|WALK`(블록·구간은 `null` = 상속) · 장소의 `regionIdx` 는 같은 Day 블록 · **장소의 실제 지역 = 블록 지역** (특별·광역시·세종 시도코드 1~8 은 시 단위로 `gugunCode` 를 버림, 도는 시·군 단위) · `regions` 가 비면 서버가 자동으로 묶음 (예전 클라이언트 호환).
`Plan` 요약 : `planId, userId, userName, title, startDate, endDate, budget, memo, isPublic, hit, engagedHit, itemCount, totalCost, thumbnail, createdAt, updatedAt` · 권한을 통과해 상세를 열면 조회수를 센다.

다른 회원의 공개 계획을 보거나 복사할 때 직접 고른 장소의 상세 주소와 카카오 장소 ID를 가린다. 일반 장소의 위경도는 그대로 유지한다. 직접 고른 숙소(`HOTEL`)는 이름을 "숙소"로 표시하고 장소와 지도 좌표를 모두 `null`로 반환한다. 숙소에 연결된 저장 경로도 가린다.

안정 ID (`14_plan_uid.sql`) : 블록·장소의 `uid` 는 요청에 실어 보내면 그대로 저장되고(영문·숫자·하이픈 36자까지, 같은 계획 안에서 겹치면 400), 없으면 서버가 UUID 를 만든다. 저장할 때마다 `itemId`·`regionId` 는 새 번호가 되지만 `uid` 는 유지된다 — 공동 편집 op 는 `uid` 로 위치를 가리킨다 (`ROOM_PLAN_OPS.md`).

`PlanRegion` : `regionId, uid(안정 ID), dayNo, seq, sidoCode, gugunCode, mode, name`(시 단위는 시도 이름, 시·군 단위는 구군 이름)

Day 별 출발 시각 (`16_day_plan.sql`) : `dayStarts` 는 Day 순서대로 `"HH:mm"` 또는 `null`(= `dayStart`). Day 수보다 길면 뒤를 자르고, 형식이 틀리면 400. 응답의 `plan.dayStarts` 도 같은 모양(저장된 것이 없으면 빈 배열). 계획 복사에도 따라간다.

직접 고른 위치 (`17_custom_places.sql`, 설계 `CUSTOM_PLACES_PLAN.md`) : 장소는 `attractionNo` **또는** `place` 둘 중 하나만(둘 다·둘 다 없음 400). `place = { name(1~100자), addr(200자), lat, lng(국내), sidoCode, gugunCode(시 단위면 null), kind: PLACE|HOTEL(없으면 PLACE), kakaoId(숫자 20자, 찍은 곳은 null) }` — 지역 코드는 `/api/places` 가 준 값을 그대로 보낸다(없는 시도·구군 400). 블록 지역은 관광지와 같은 규칙으로 `place.sidoCode·gugunCode` 에서 계산. 조회 응답에서 표시 값(`title, latitude, longitude, areaCode, siGunGuCode, sidoName, gugunName`)은 위치 값으로 채우고, `kind=HOTEL` 이면 `contentTypeId=32`(숙박과 같게). 복사에도 따라간다.

출발지·귀가지 (`18_plan_endpoints.sql`, 설계 `CUSTOM_PLACES_PLAN.md` 4절) : 요청 `origin`(위치 또는 null), `returnMode`(`SAME` 출발지로·기본 / `PLACE` returnTo 로 / `NONE` 편도), `returnTo`(PLACE 일 때 필수, 아니면 버림), `returnTransit`(귀가 교통편 하나, 귀가지가 없으면 400), `returnLegMode`·`returnLegChoice`(마지막 장소 → 같은 지역 귀가지 구간의 이동 수단 `CAR·TRANSIT·WALK`·고른 경로 JSON, null = 자동, 귀가지가 없으면 버림 — `21_return_leg.sql`). 위치 검사는 직접 고른 위치와 같고 종류는 `HOME`, `sidoName·gugunName` 은 서버가 DB 이름으로 채운다. 출발지가 있으면 `transits` 에 `toRegionIdx: 0`(출발지 → 첫 블록) 도 받는다(없으면 400). 응답은 `plan.origin·returnMode·returnTo·returnLegMode·returnLegChoice` 와 `returnTransit`(따로) — **내 계획이 아니면** 출발지·귀가지·귀가 교통편·귀가 구간·첫 블록으로 오는 교통편·첫 장소 고른 경로를 빼고 준다. 남의 계획을 복사할 때도 가져오지 않는다.

경비 (`38_plan_cost_extras.sql`) : 요청 `moveFare`(1인 시내 교통비)·`moveFarePublic`(그중 출발지·귀가지 구간을 뺀 값)·`parkingCost`(예상 주차비). 편집 화면이 계산해 보내며 0~1억 원, null = 모름, 범위 밖은 400. 남의 계획 응답은 `moveFare` 에 공개용 값을 담고 `totalCost` 도 그 값으로 계산한다.

`PlanItem` : `itemId, uid(안정 ID), planId, dayNo, seq, regionIdx, attractionNo(직접 위치면 null), place(관광지면 null), visitTime(도착 고정), stayMinutes(체류 시간 분 0~1440 — 구경·식사·쉬는 시간 포함, null = 유형별 기본), cost, memo, pinned, legMode` + 조인(`title, firstImage1, latitude, longitude, contentTypeId, areaCode, siGunGuCode, sidoName, gugunName`)

## 직접 고른 위치 (로드맵 3-1, 카카오 로컬)

| Method | URL | 권한 | 설명 |
|---|---|---|---|
| GET | `/api/places/status` | 공개 | 카카오 장소 검색 연결 설정 여부 → `{ available: boolean }`. 외부 호출 없이 설정만 확인 |
| GET | `/api/places/search?q=&lat=&lng=&rect=` | 🔒 | 카카오 키워드 검색(최대 15곳) → `{ places:[PlaceResult], live, notice }`. 선택 값 `rect=minLng,minLat,maxLng,maxLat`로 지도 범위 제한(잘못된 범위는 400). `lat·lng`를 주면 현재 요청 좌표 기준 `distance`(m), `rect`도 함께 주면 가까운 순. 그 외에는 정확도순. 시도를 못 맞추는 곳(국외)은 뺀다. 10분 캐시. 연결 설정이 없으면 `live:false, places:[]` |
| GET | `/api/places/reverse?lat=&lng=` | 🔒 | 지도 찍기 : 좌표 → `PlaceResult`(이름 = 건물 이름, 없으면 주소). 주소는 반올림한 좌표 기준으로 조회하고 `lat`·`lng`는 현재 요청 좌표로 반환한다. 국외 좌표·주소 없는 곳(바다) 400 |

- `PlaceResult` : `{ kakaoId, name, addr(도로명 우선), lat, lng, sidoCode, gugunCode, sidoName, gugunName, category, kind(숙박이면 HOTEL — 추천값), distance }` → 그대로 계획 장소의 `place` 로 쓴다.
- 지역 코드 : 카카오 주소 앞 두 마디("경기 수원시 팔달구")를 시도 이름표 + `guguns` 이름으로 바꾼다. 구군을 못 맞추면 그 시도에서 가장 가까운 관광지의 구군. 비로그인 401 (카카오 쿼터).

## 주변 주차장·예상 주차비

| Method | URL | 권한 | 설명 |
|---|---|---|---|
| GET | `/api/parking/near?lat=&lng=&stay=60` | 🔒 | 좌표 반경 500m 이내 주차장 최대 5곳(카카오 PK6, 가까운 순)과 공공데이터 주차장 요금(전국주차장정보표준데이터 + 부산광역시 공영주차장 정보 조회) 메모리 색인 기준 예상 주차비 → `{ live, items: [ParkingLot] }`. 카카오 주차장 목록은 반올림한 좌표(소수 4자리) 기준 30분 캐시. `distance`는 현재 요청 좌표와 주차장 사이의 직선거리(m)다. 요금 색인은 첫 요청 때 백그라운드로 전체 쪽을 적재하고 24시간 뒤 갱신한다(적재 중·실패·데이터에 없는 지역/주차장은 `fee:null, estimatedFee:null`). 연결 설정이 없거나 카카오 호출이 실패하면 `{ live:false, items:[] }`. 국내 좌표 밖·`stay` 0~1440 범위 밖은 400 |

- `ParkingLot` : `{ name, addr, distance(m), lat, lng, placeUrl, fee: { free, basicMinutes, basicFee, unitMinutes, unitFee, dayFee } \| null, estimatedFee(원 \| null) }`
- 요금 매칭 : 카카오 주차장 좌표 기준 직선거리 100m 이내 후보 중 이름 유사도(≥ 0.3)가 가장 높은 것을 우선 선택하고, 유사도가 낮아도 50m 이내 후보가 있으면 가장 가까운 것을 채택한다. 표준데이터에 없는 지역이나 주차장은 `fee: null`, `estimatedFee: null`로 내려 준다.
- 예상 요금 : 무료면 `0`, 유료면 `기본요금 + ceil(max(0, stay - 기본시간) / 단위시간) × 단위요금`(1일권 있으면 그 이하로 제한), 요금 정보가 없으면 `null`.

## 길 최적화 (로드맵 2)

| Method | URL | 권한 | 설명 |
|---|---|---|---|
| POST | `/api/routes/legs` | 공개 | `{ legs:[{ from:{lat,lng}, to:{lat,lng}, mode }] }` (40개까지) → `{ legs:[RouteLeg], live }` |
| POST | `/api/routes/options` | 🔒 | `{ from:{lat,lng}, to:{lat,lng}, mode }` → `{ options:[RouteOption], live }` 한 구간의 경로 후보 (이동 방법 고르기) |
| POST | `/api/routes/optimize` | 🔒 | `{ mode, autoWalk, stops:[{ lat, lng, pinned, visitTime }], start?, end? }` → `{ order, beforeMin, afterMin, exact }`. `start`·`end` (`{ lat, lng }`, 선택) = 블록 앞뒤에 정해진 위치(도착역·앞 블록 마지막 장소·전날 숙소 / 다음 출발역·다음 블록 첫 장소, Day 전체 최적화). `start` 가 있으면 첫 장소도 옮길 수 있고, 분 합계에 앞뒤 위치까지의 이동이 들어간다 |

- `RouteLeg` : `mode, minutes, meters, fare(대중교통 요금·자동차 통행료, 없으면 null), path([[위도, 경도]…], 200점까지), estimated`
- `KAKAO_REST_KEY` 가 없으면 `live=false`, 모두 직선거리 추정값. 키가 있어도 카카오 호출이 실패하거나 경로가 없으면 그 구간만 추정값.
  대중교통 경로가 없는 3km 이내 구간은 도보 경로로 다시 찾는다. 구간별 메모리 캐시는 최대 10분이며, `enjoytrip.route.store-enabled`(기본 `false`)가 꺼져 있으면 `route_cache`를 읽거나 쓰지 않는다.
- `RouteOption` : `mode, label(지하철·버스·버스+지하철 / 추천·최단 시간·최단 거리 / 넓은 길 우선·최단 경로·편안한 길), minutes, meters, fare, taxiFare, transfers, walkMinutes, steps:[{ type: WALKING|SUBWAY|BUS, name, from, to, minutes, meters, stops }], path, estimated`
  — 대중교통은 한 번 호출로 받은 경로 시간순 10개, 자동차·도보는 3가지 기준(같은 결과는 하나). 구간·수단별 메모리 캐시는 최대 10분. 키가 없거나 실패하면 추정 하나
- 최적화 : 첫 장소·`pinned`·좌표 없는 장소는 제자리, `visitTime` 이 있는 장소끼리는 시각 순서 유지. 비용은 추정 이동 시간(카카오 호출 없음), 12곳 이하는 정확해.
- 400 : 이동 수단이 `CAR|TRANSIT|WALK` 가 아님, 좌표가 국내 범위 밖, 구간 40개 초과
- 비로그인 `legs` 요청은 최근 1분에 세션당 6회, 최근 1시간에 IP당 300구간까지 허용한다. 한도 초과 시 429.

경로는 소수 5자리로 반올림한 좌표 기준으로 캐시한다. 응답 경로선의 양 끝은 현재 요청의 좌표로 채운다.

## 도시 간 교통편 (로드맵 2 ④, TAGO)

| Method | URL | 권한 | 설명 |
|---|---|---|---|
| GET | `/api/transit/stations?mode=&sidoCode=&region=&sido=` | 🔒 | 블록 지역에 맞는 역·터미널·공항 추천 → `{ stations:[{ id, name, city, recommended }], live }` (30곳까지) |
| GET | `/api/transit/stations?mode=&q=` | 🔒 | 이름 검색 |
| GET | `/api/transit/locate?mode=&name=&lat=&lng=` | 🔒 | 역·터미널·공항 좌표 (공항 15곳은 내장 좌표, 역·터미널은 카카오 키워드 검색 블록 주변 20km 먼저·실패하면 한 번 더) → `{ found, placeName, lat, lng }` — 카카오 키가 없거나 못 찾으면 `found:false` |
| GET | `/api/transit/routes?mode=EXPRESS\|INTERCITY&fromRegion=&fromSido=&fromSidoCode=&toRegion=&toSido=&toSidoCode=` | 🔒 | 두 블록 지역 사이 **오늘 실제로 편이 있는 터미널 쌍** → `{ pairs:[{ fromId, fromName, toId, toName, count }], notice, live }` (편 많은 순 6개). 지역마다 추천 터미널 6곳(이름 단위)을 조합해 묻고, 같은 이름의 다른 ID(동대구 7개 등)까지 본다. 쌍별 결과는 반나절 캐시 · 처음은 수 초 걸림. 없으면 빈 목록 + `notice`(직행 없음 / 그 지역 터미널 정보 없음) |
| GET | `/api/transit/timetable?mode=&from=&to=&date=YYYY-MM-DD&fromName=&toName=` | 🔒 | 그날 운행편(출발 시각순) → `{ options:[{ mode, carrier, vehicleNo, depName, arrName, depTime, arrTime, minutes, fare }], notice, live, referenceDate }`. **고속·시외버스는 날짜와 상관없이 오늘 시간표**(같은 이름 터미널의 모든 ID 를 물어 합침) 를 요청한 날짜로 옮겨 돌려준다 (`referenceDate`=오늘, `notice` 에 "실제 예매 시간표·요금은 다를 수 있음" 안내) — TAGO 가 고속은 약 2일 뒤까지·시외는 당일만 주고, 고속버스는 대부분 매일 같은 시각에 다닌다. 오늘 편이 없으면 빈 목록 + 안내. 빈 결과는 캐시하지 않는다 |

- `mode` : `TRAIN`(열차) · `EXPRESS`(고속버스) · `INTERCITY`(시외버스) · `AIR`(국내항공). 역 목록은 하루, 시간표는 10분 캐시.
- `notice` : 키 없음(`live=false`) · 지난 날짜 · **시외버스는 오늘만** · 운행편 없음. TAGO 시외버스 터미널은 전라·경상 위주(서울·경기·강원·충청은 거의 없음).
- 시간표는 참고용 (좌석·예매 없음). 400 : 수단·역 ID(영숫자 30자) 오류.
- 계획 저장 `PlanRequest.transits` : `[{ toRegionIdx, mode(+CAR·TRANSIT), fromKey, toKey, fromId, fromName, toId, toName, carrier, vehicleNo, depTime, arrTime, minutes, fare }]`
  + 역 좌표 `fromLat, fromLng, toLat, toLng`(역까지 가는 길) — 도착 블록(첫 블록 제외)마다 하나, 조회 응답 `transits` 도 같은 모양. 목록의 `totalCost` 에 교통비가 더해진다.

시간표의 출발·도착 이름은 TAGO에서 받은 값을 쓰고, 누락되면 현재 요청의 `fromName`·`toName`을 사용한다. TAGO 오류에는 서비스 안내 문구를 반환한다.

## 핫플레이스 (F105)

핫플 응답에 업로드 원본 파일명 `originalName`은 포함하지 않는다.

| Method | URL | 권한 | 설명 |
|---|---|---|---|
| GET | `/api/hotplaces?contentTypeId=&sidoCode=&sort=latest\|popular\|views&mine=true&page=&size=` | 공개 | 목록 (로그인하면 `liked` 포함, `popular` = 좋아요순, `views` = 많이 본 순, `mine=true` = 로그인 사용자의 핫플만, `hit` 포함) |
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

Google 뉴스 RSS는 매일 서울 06:00 브리핑 배치에서 수집한다(일반 키워드 3개 + 시도별 검색, 요청 간 1초). `link_hash`로 중복 저장을 방지하고 90일 지난 뉴스는 매일 서울 03:30에 삭제한다.

## 전기차 충전소 (F114)

| Method | URL | 설명 |
|---|---|---|
| GET | `/api/ev-chargers?lat=&lng=&radiusKm=3` | 반경(1~20km) 충전소 → `{ mock, stations: [{ statId, statNm, addr, lat, lng, useTime, busiNm, total, available, charging, broken, fast, distanceKm, state: "ok"\|"use"\|"off" }], notice }` — 키가 있으면 시군구별 마지막 실제 데이터를 바로 돌려주고 5분이 지났으면 뒤에서 새로 받음. 처음 받는 지역은 8초까지 기다리고, 늦거나 실패하면 샘플(`mock: true`) + `notice` 안내, 일부만 받았으면 받은 만큼(`mock: false`) + `notice`. `notice` 가 있으면 화면이 5초 간격으로 최대 4번 다시 조회 |

좌표에서 가까운 시군구부터 `zcode`(시도 2자리)+`zscode`(시군구 5자리)로 3곳씩 조회하고, 찾은 50곳보다 먼 시군구는 조회하지 않는다. 9,999건이 넘으면 다음 쪽까지 받는다. 시군구 범위는 `resources/data/ev-districts.csv`. 시군구별 데이터를 5분 캐시(최대 80곳). API 키(`DATA_GO_KR_KEY`)가 없거나 `ENJOYTRIP_MOCK=true` 면 `resources/sample/ev-sample.json` 샘플(`mock:true`).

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
| PUT | `/api/admin/auth/password` | `{ currentPassword, newPassword }` — 현재 비밀번호가 맞아야 바뀐다. 변경하면 현재 세션을 제외한 이 관리자의 로그인 세션이 종료된다. |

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
| GET 🔐 | `/api/admin/plans?keyword=&page=1&size=10` | 공개 개인 계획 목록. 제목·작성자 이름 검색, 추천이 먼저. `planId`, `title`, `userName`, `hit`, `likeCount`, `featured`, `featuredNote`를 사용한다. |
| PUT 🔐 | `/api/admin/plans/{id}/featured` | `{ featured, note? }` → `{ message }`. 추천 한 줄은 최대 100자, 해제하면 한 줄도 지운다. 비공개 계획은 400. 추천 변경을 관리 기록에 남긴다. |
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

### 지역 여행 이슈 데일리 브리핑 (F135)

| Method | URL | 응답 |
|---|---|---|
| POST 🔐 | `/api/admin/briefings/run?reportDate=YYYY-MM-DD` | 생성·재개 202, 기존 완료 200. `{ reportDate, executionId, status, disposition }`. `disposition`은 `STARTED`, `RESTARTED`, `ALREADY_COMPLETED` |
| GET 🔐 | `/api/admin/briefings?page=1&size=20` | 발행일 내림차순의 `PageResponse`. 항목은 `{ briefingId, reportDate, executionId, status, articleCount, aiCount, fallbackCount, failedFeeds, pdfAvailable }`. 헤더 전 `briefingId`는 null, 집계는 0. page 최소 1, size 1~50 |
| GET 🔐 | `/api/admin/briefings/{briefingId}/pdf` | 완료되고 저장 해시와 일치하는 PDF. `application/pdf`, attachment `briefing-YYYY-MM-DD.pdf`, Content-Length, Cache-Control `no-store` |

실행 요청의 발행일을 생략하면 서울 기준 오늘이다. 잘못된 날짜, 미래, 이력 없는 과거는 400이고 실행 중·복구 필요는 409다. PDF는 ID나 게시 파일이 없으면 404, 발행 전이면 409, 파일 손상·경로 불일치면 500이다.

감사 대상은 `BRIEFING`이다. `BRIEFING_RUN`은 발행일, `BRIEFING_DOWNLOAD`는 브리핑 ID, `BRIEFING_LIST`는 null을 대상 ID로 쓴다. 기존 `POST /api/admin/news/crawl`은 뉴스 목록 수집과 `NEWS_CRAWL` 기록을 수행한다. 브리핑 실행에는 기사 스냅샷 선정·요약·PDF 게시가 포함된다. [브리핑 운영 문서](batch/README.md)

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
| POST | `/api/ai/chat/stream` | `{ conversationId?, message, roomId?, greeting? }` → **SSE** (`text/event-stream`). 아래 이벤트 표 참고. 로그인 선택 (`roomId` 지정 새 대화는 로그인·방 멤버 필수, 아니면 403) |
| GET 🔒 | `/api/ai/rooms/{roomId}/briefing` | 여행방 상황을 분석한 AI 첫 인사와 500자 요약 `{ greeting, contextNote }`. 방 멤버만 (아니면 403). AI 키가 없거나 실패하면 규칙 문장으로 대체 |
| GET 🔒 | `/api/ai/conversations` | 내 대화 목록 `[{ conversationId, userId, title, createdAt, updatedAt }]` (최근 수정 순). `title` 은 첫 사용자 메시지 앞 30자 |
| GET 🔒 | `/api/ai/conversations/{id}` | `{ conversation, messages: [{ messageId, conversationId, role(USER\|ASSISTANT), content, draftId, createdAt }], drafts: [ItineraryDraft] }` |
| DELETE 🔒 | `/api/ai/conversations/{id}` | `{ message: "대화를 지웠어요." }`. 메시지·초안도 함께 삭제 |
| GET | `/api/ai/drafts/{id}` | `ItineraryDraft`. 로그인이면 내 대화의 초안, 비로그인이면 세션의 초안 (좌표가 비어 있으면 서버가 보강) |
| GET | `/api/ai/drafts/{id}/alternatives?dayNo=&seq=` | F3 초안 장소 1클릭 교체 후보 → `{ items: [{ attractionNo, name, contentType, addr, image, lat, lng, distanceKm }] }` (LLM 호출 없이 근처 같은 종류 최대 3곳, 현재 초안에 이미 있는 장소 제외) |
| PATCH | `/api/ai/drafts/{id}/items` | F3 `{ dayNo, seq, attractionNo }` → 갱신된 `ItineraryDraft` (LLM 호출 없이 해당 항목을 교체하고 DB·세션 초안을 갱신. 이미 일정에 있는 장소면 409) |
| POST 🔒 | `/api/ai/drafts/{id}/plan` | 선택 본문 `{ "startDate": "YYYY-MM-DD", "title": "여행 제목" }` → **201** `{ planId, message: "여행 계획으로 저장했어요." }`. 초안을 비공개 여행 계획으로 저장한다. 제목을 생략하거나 비워 보내면 초안 제목 규칙을 적용한다. 지역 블록은 서버가 자동으로 묶고, 경로·교통 API 는 부르지 않는다. 날짜 미정 초안에 시작일이 없거나 과거일 때, 날짜 형식이 틀릴 때, 제목이 100자를 넘을 때, 담긴 장소가 없을 때 400. 남의 초안은 403 |

대화·초안 조회·삭제에서 **남의 대화이거나 없는 id 는 같은 403** 이다 (존재 여부를 알려 주지 않음).

**초안 → 계획 저장 규칙 (F120)**. 제목을 생략하거나 비워 보내면 초안 제목을 쓰고, 초안에도 제목이 없으면 "{지역} 여행" 또는 "AI 추천 여행"을 쓴다(최대 100자). 날짜 미정 초안은 한국 시간 기준 오늘 이후의 `startDate`가 필요하며, 끝나는 날은 시작일에 일차 수에서 1을 뺀 만큼 더해 정한다. 날짜가 있는 초안은 본문 없이 저장하면 초안 날짜를 쓰고, 새 시작일을 보내면 기존 기간만큼 옮긴다. 장소는 일차·순서대로 담고 머무는 시간(1~1440분일 때만)과 장소 메모(추천 이유와 비 올 때 실내 대안, 최대 300자)를 옮긴다. 여러 도시 초안에 `moves`가 있으면 해당 일차 첫 지역 블록의 교통편(`PlanTransit`)으로 함께 저장하며, `estimated=true`인 이동편은 수단(`mode`)과 소요 시간(`minutes`)만 저장한다. 계획 메모에는 인원과 가정한 내용을 넣는다(최대 1000자). 편집기에서 방문 시각은 하루 시작·머무는 시간·이동 시간으로 계산한다. 같은 초안을 다시 저장하면 새 계획이 하나 더 생긴다.

모델을 부를 수 있는 HTTP 요청(대화·스트림·추천·일정 생성·여행방 인사말·취향 추천 AI 설명·영수증 읽기)은 세션당 분당 10회, IP당 분당 20회·하루 100회까지 허용한다. 비로그인은 대화·스트림·추천을 합쳐 세션당 하루 10회(`AI_GUEST_SESSION_LIMIT`, 0이면 제한 없음)까지 쓰고, 넘으면 로그인 안내와 함께 429를 받는다. AI 키가 없으면 이 횟수는 세지 않는다. 전체 모델 호출은 `enjoytrip.ai.daily-limit`(기본 500회)으로 제한하며, 배치 요약에도 적용한다. 하루 한도는 한국 시간 자정에 갱신한다. 전체 한도 초과 시 가능한 경우 규칙 기반 결과로 대체하고, 대체가 없는 요청은 429를 반환한다. 스트림이 시작된 뒤 후속 모델 호출에서 한도를 넘으면 SSE `error` 이벤트로 알린다.

**스트림 요청 규칙** : `message` 필수, 500자 이하 (400) · 세션당 분당 10회, 비로그인은 세션당 하루 10회 (429) · 대화 소유가 아니면 403 · 동시 처리 한도를 넘으면 503. 이 오류들은 스트림을 열기 전에 보통의 JSON(`{ message }`)으로 온다. `conversationId` 가 없으면 새 대화. 스트림은 90초가 지나면 끊긴다. 여행방에서 시작한 대화는 후속 요청도 그 방에 연결된다. 응답 전송 직전에 멤버 권한을 다시 확인하며, 권한을 잃으면 스트림을 종료한다. 방 정보가 저장되는 새 대화부터 적용한다. AI 키가 없으면 안내 문구를 `answer` 로 보내고 `done` 으로 끝난다.

**여행과 무관한 질문** (`ai/scope/TravelScope`) : 여행 질문만 받을 수 있다고 안내하고 도구·장소 조회를 하지 않는다. 모델 호출을 따로 늘리지 않는다.
- 규칙 : 코딩·주가·숙제처럼 분명하고 여행 관련 말(지역 이름, 일정, 맛집, 날씨 등)이 하나도 없으면 모델을 부르지 않고 안내한다. 비로그인 하루 횟수와 전체 하루 한도를 쓰지 않는다. 분당 한도와 IP 한도는 그대로 적용한다.
- 모델 : 나머지는 대화 모델이 판단한다. 여행과 무관하면 약속한 표시만 답하고, 서버가 안내 문구로 바꾼다.
- 인사, 감사, 앞 대화에 이어지는 짧은 답, 날씨·교통·예산·준비물·충전소, 서비스 사용법은 평소처럼 답한다. 섞인 질문은 여행 부분에만 답한다.

| 이벤트 | data (JSON) | 설명 |
|---|---|---|
| `conversation` | `{ id, title }` | 새 대화일 때 맨 처음 1회 |
| `step` | `{ text }` | 진행 단계 문구 (여러 번) |
| `draft` | `ItineraryDraft` | 일정 초안을 만들었을 때 `answer` 앞에 1회 |
| `answer` | `{ text, offTopic }` | 최종 답변. `offTopic=true` 면 여행과 무관한 질문이라 안내만 한 것이고, 화면이 예시 질문 버튼을 함께 보여 준다 |
| `done` | `{}` | 정상 종료 |
| `error` | `{ message }` | 처리 중 오류 (스트림 시작 뒤) |

`ItineraryDraft` : `draftId, conversationId, title, region { sidoCode, gugunCode, name }, startDate, endDate, people, assumptions[], mode("AI"\|"SIMPLE"), days[], issues[], warnings[], createdAt, undated, dayRegions[], moves[]`

- 일차 안에서 좌표 직선거리로 방문 순서를 정리한다. 최종 식사·고정 방문·숙소 시각과 이동 시간에 맞는 순서만 적용한다. 전날 숙소가 있으면 다음 날 동선의 출발점으로 계산한다. 장소의 일차 배정은 유지한다.
- `days[].items[].fixedTime`은 사용자가 명시한 고정 방문 시각인지 나타낸다. 일반 추천 시각과 식사 시각, 기존 초안에서 누락된 값의 기본값은 `false`다.
- `days[]` : `{ dayNo, date, weather { summary, icon }, items[] }` · `items[]` : `{ seq, attractionNo, name, contentType, time, stayMin, reason, indoorAlt { attractionNo, name }, lat, lng, fixedTime }`
- `undated=true`이면 `startDate`, `endDate`, 각 일차의 `date`와 `weather`가 모두 `null`이다. `days`의 길이는 요청 기간(당일은 1일)이다. 기존 초안에 `undated`가 없으면 `false`로 읽는다.
- `dayRegions[]` : 여러 도시 초안일 때 일차 순서대로 각 날의 지역 `{ sidoCode, gugunCode, name, gugunCodes }` 목록. 한 시도 여행이거나 기존 초안이면 `null`이다.
- `moves[]` : 여러 도시 초안의 도시 사이 이동편 목록 `{ dayNo, from, to, mode, carrier, vehicleNo, depId, depName, arrId, arrName, depTime, arrTime, minutes, fare, estimated, reference }`. `mode`는 `PlanTransit.MODES`(`TRAIN|EXPRESS|INTERCITY|AIR|CAR|TRANSIT`), 시각은 `"HH:mm"`. `reference=true`는 오늘 시간표를 참고한 경우, `estimated=true`는 시간표를 받지 못해 거리로 어림한 경우(역·시각·요금은 `null`). 한 시도 여행이거나 기존 초안이면 `null`이다.
- `issues[]` : `{ kind(AVOID\|RECOMMEND), target, reason, source { type(NEWS\|WEATHER), newsId, link, title } }` — 피할 곳·추천은 근거(뉴스·날씨)가 있을 때만 붙는다
- `mode=SIMPLE` 은 간단 모드(시드 기준 가까운 3곳·구군 내 음식점)

### 화면 속 AI 추천 (관광지 찾기·편집기·여행방 공용)

| Method | URL | 요청 → 응답 |
|---|---|---|
| POST | `/api/ai/recommend` | `{ query, page?, sidoCode?, gugunCode?, bounds?: { minLat, maxLat, minLng, maxLng }, nearLat?, nearLng?, excludeNos?: [], contextNote?, limit? }` → `{ message, items: [{ attractionNo, name, contentType, reason, image, lat, lng, addr, contentTypeId, areaCode, siGunGuCode, sidoName, gugunName }], ai, kind }`. 로그인 선택 |

- `query` 필수(1~200자, 빈 값 400 `"무엇을 찾는지 알려 주세요."`), `contextNote` 최대 300자, `limit` 기본 6(최대 10), 세션당 분당 요청 제한 적용(429).
- DB 후보(최대 120곳) 안에서만 추천하며, AI 키가 없거나 8초 안에 응답하지 못하면 규칙 기반 상위 결과를 돌려준다(`ai: false`, `reason`은 유형·구군 사실 정보만).
- `kind` 가 `PLACE` 가 아니면 `items` 는 비어 있고 `message` 를 그대로 보여 준다. 종류는 장소를 고르는 같은 모델 호출에서 함께 받는다.

| `kind` | 뜻 |
|---|---|
| `PLACE` | 장소 추천 (맞는 곳이 없으면 빈 목록) |
| `TALK` | 인사·감사. 분명한 인사는 모델 없이 답한다 |
| `HELP` | 날씨·교통·일정·예산·준비물·사용법처럼 장소 추천으로 답할 수 없는 여행 질문. 화면이 같은 질문으로 `/ai` 를 여는 링크를 보여 준다. AI 답을 못 받으면 낱말 규칙으로 가린다 |
| `OFF_TOPIC` | 여행과 무관한 질문. 분명하면 모델·DB 조회 없이 답하고 비로그인 횟수를 쓰지 않는다 |
| `UNCLEAR` | AI 를 못 쓰는 동안 여행 질문인지 알 수 없고 이름이 맞는 장소도 없을 때. 인기 장소로 채우지 않고 다시 묻는다 |

### 관리·시연용 (12회차, 그대로 유지)

| Method | URL | 설명 |
|---|---|---|
| POST | `/api/ai/chat` | 단일 Tool·AI 자동·플래너 모드 한 번에 응답 (`AiRestController`). 새 화면은 쓰지 않는다 |
| GET | `/api/ai/tools` | Tool 목록 `[{ key, name, description }]` (현재 15개 메서드) |
| GET | `/api/ai/status` | `{ aiAvailable, model }` |

## 친구 (가벼운 친구 기능, `FriendRestController`)

친구가 되면 여행방에 링크 없이 바로 넣을 수 있다 (`POST /api/rooms/{id}/members`). 전부 🔒 로그인.

| Method | URL | 요청 → 응답 |
|---|---|---|
| GET | `/api/friends` | → `{ friends, received, sent }` — 각 항목 `{ userId, userName, at }` (친구는 친구가 된 시각, 요청은 요청 시각, 최근 순) |
| GET | `/api/friends/suggestions` | → `[{ userId, userName, rooms }]` 같은 여행방 멤버 중 아직 친구·요청이 아닌 사람 (함께 있는 방 수 순, 10명) |
| POST | `/api/friends/requests` | `{ userId }` → `{ status, message }` — `PENDING`(요청 보냄). 상대가 먼저 나에게 보내 두었으면 바로 `ACCEPTED` |
| POST | `/api/friends/requests/{userId}/accept` | → `{ message }` 받은 요청 수락 (보낸 쪽은 수락 못 함 → `404`) |
| DELETE | `/api/friends/requests/{userId}` | → `{ message }` 받은 요청이면 거절, 보낸 요청이면 취소 |
| DELETE | `/api/friends/{userId}` | → `{ message }` 친구 끊기 (같이 있는 여행방은 그대로) |

| 상황 | 상태 · 메시지 |
|---|---|
| 빈 아이디 / 내 아이디 | `400 친구의 아이디를 써 주세요.` / `400 내 아이디예요.` |
| 없는 아이디 · 관리자 계정 | `404 없는 아이디예요.` |
| 이미 친구 / 이미 요청함 | `409 이미 친구예요.` / `409 이미 요청을 보냈어요. …` |
| 친구 200명 · 대기 중인 보낸 요청 50개 넘음 | `409` |
| 대기 요청이 없는데 수락·거절 / 친구가 아닌데 끊기 | `404` |

## 여행 취향 밸런스 게임 (`TasteRestController`)

| Method | URL | 요청 → 응답 | 권한 |
|---|---|---|---|
| GET | `/api/taste/questions` | → `{ set, minPicked, axes:[{key,left,right}], questions:[{no,axis,emojiA,a,emojiB,b}] }` (어느 쪽이 + 인지는 안 보냄) | 누구나 |
| POST | `/api/taste/preview` | `{ answers }` → 저장 없이 `TasteProfile` 계산. `userId`·`updatedAt`은 `null`, 답은 포함. 저장과 같은 최소 선택 수를 충족하지 못하면 400. | 누구나 |
| GET | `/api/taste/me` | → `TasteProfile`, 아직 안 했으면 `204` | 🔒 |
| PUT | `/api/taste/me` | `{ answers }` → `TasteProfile` (다시 하면 덮어씀) | 🔒 |
| DELETE | `/api/taste/me` | → `{ message }` 결과 지우기 | 🔒 |

- `answers` : 질문 순서대로 `A`·`B`·`-`(상관없어요) 12글자. 길이·글자가 틀리면 `400 모든 질문에 답해 주세요.`, 고른 답(A·B)이 6개보다 적으면 `400 적어도 6개는 골라 주세요.`
- `TasteProfile` : `{ userId, typeName, tags, scores, answers, updatedAt }`. `scores` 는 축 6개(`pace` 여유↔빡빡 · `active` 힐링↔액티브 · `nature` 도시↔자연 · `food` 구경↔먹방 · `culture` 트렌드↔역사·문화 · `budget` 가성비↔플렉스) 각각 -100 ~ 100. `typeName` 은 가장 센 축의 형용사 + 두 번째 축 이름(예 "느긋한 자연파"), `tags` 는 센 순서로 최대 3개(`#여유`).
- 질문 목록을 바꾸면 `set` 을 올리고, 예전 `set` 결과는 없는 것(다시 하기)으로 본다.

### 여행방 취향 합의 (`RoomTasteController`)

방 멤버끼리는 서로의 취향 결과(유형·점수)를 볼 수 있다. 새 테이블은 없다(`user_tastes` + 방 찜만 읽음).

| Method | URL | 요청 → 응답 | 권한 |
|---|---|---|---|
| GET | `/api/rooms/{id}/taste` | → `RoomTasteSummary` | 멤버 |
| GET | `/api/rooms/{id}/taste/recommendations?sidoCode=&gugunCode=&scope=` | → `{ sidoCode, gugunCode, people, items:[Pick], scope, aiSummary, aiGenerated }` 우리 방 취향 맞춤 여행지 12곳. `sidoCode=ALL`(또는 `scope=all`)이면 **전국** 추천(`scope:"ALL"`, `sidoCode:0`), 숫자 시도 코드면 그 지역(`scope:"REGION"`). 숫자가 아닌 값은 400 | 멤버 |

- `RoomTasteSummary` : `{ members:[{userId,userName,done,typeName,tags,scores}], group, groupScores, defaultSido }`. 테스트를 안 한 멤버는 `done:false`, 점수 없음.
- `group` : `{ count, typeName, tags, axes:[{key,left,right,mean,min,max,state,text}], tips, perDay }`. `state` 는 `AGREE`(평균이 ±50 이상, "다 같이 여유") · `SPLIT`(2명 이상이고 최고−최저 ≥ 150, "힐링 vs 액티브 갈려요") · `MIXED`(반반). `tips` 는 갈린 축마다 맞추는 요령, `perDay` 는 여유↔빡빡 평균으로 정한 하루 장소 수 안내.
- `defaultSido` : 방 찜에서 가장 많은 시도. `sidoCode` 를 안 보내면 이 값을 쓰고, 둘 다 없으면 `400 추천받을 지역(시도)을 골라 주세요.`
- 추천 후보 : 그 지역의 관광지(12)·문화시설(14)·레포츠(28)·쇼핑(38)·음식점(39) 중 사진이 있고 이 방에서 아직 찜하지 않은 곳. 유형·이름으로 축 특징을 붙여(음식점은 먹방만) 방 평균과 맞는 만큼 점수를 매긴다. 유형마다 최대 4곳, 음식점은 먹방 평균에 따라 4/2/1곳. 동점은 방마다 다르게 섞는다.
- 전국 추천 : 시도마다 후보를 300곳씩(`area_code` 인덱스, 쿼리 1번)만 뽑아 점수를 매기고 **시도당 최대 2곳**, 유형 제한은 그대로, 총 12곳. 지역 추천은 기존 그대로.
- AI 설명 : `aiSummary` = 방 취향 한두 문장 요약(200자 이내), `Pick.aiReason` = 장소마다 한 줄 이유(80자 이내). `aiGenerated:true` 면 LLM 이 쓴 문장, `false` 면 키가 없거나 실패·3초 초과라 규칙(태그)으로 만든 문장. LLM 결과는 방+지역+취향 단위로 10분 메모리 캐시. 프롬프트에는 멤버 이름·아이디를 넣지 않는다.
- `Pick` : `{ no, title, addr1, firstImage1, contentTypeId, latitude, longitude, score, reasons, sidoCode, sidoName, aiReason }`, `reasons` 는 맞은 취향 태그(`#자연`). 찜은 기존 `POST /api/rooms/{id}/wishes` 로 한다(화면은 메모 "취향 추천").

## 여행방 계획안

아래 경로의 공통 접두사는 `/api/rooms/{id}`이다. 방 멤버만 읽을 수 있고 계획 중인 방에서 편집과 투표를 받는다.

| 메서드 | 경로 | 동작 |
| --- | --- | --- |
| GET / POST | `/proposals` | 투표 현황 조회(`{ status, confirmedProposalId, owner, canManage, proposals }` — `canManage` = 방장 또는 공동 방장, `owner` 는 방장 본인만 true) / 제목으로 빈 안 만들기. 내 계획의 `planId` 또는 내 AI 초안의 `draftId`를 보내 복사할 수도 있다. 날짜 미정 초안도 제안할 수 있으며, 여행방이 정한 시작일(없으면 날짜 후보 첫날 또는 오늘)과 초안의 일차 수를 사용한다. |
| GET / DELETE | `/proposals/{pid}` | 버전과 일정을 포함한 스냅샷 조회 / 계획안 삭제 |
| POST | `/proposals/{pid}/ops` | `{opId, baseVersion, op}` 적용. 같은 요청은 원래 버전으로 응답한다. |
| PUT | `/proposals/{pid}/cost` | `{moveFare, moveFarePublic, parkingCost}` — 편집 화면이 계산한 시내 교통비·주차비를 저장한다(경비 표시용, 버전은 그대로). |
| PUT / DELETE | `/vote` | `{proposalId}`에 내 한 표를 둔다 / 내 표를 취소한다. |
| POST / DELETE | `/confirm` | 방장·공동 방장이 `{proposalId}`로 확정 / 확정 해제 (확정·해제 시 방 대화에 시스템 메시지 기록) |
| POST | `/takeaway` | 확정 안의 비공개 개인 복사본 `{planId}` 반환(제목 `(복사)` 없이 원본 제목 유지). 반복하면 이미 가져간 복사본을 연다. |

개인 계획에서 만든 계획안은 출발지·귀가지, 첫 출발과 귀가 교통편 및 저장 경로를 제외한다. 작성자와 방장이 같은 경우와 기존 계획안 스냅샷에도 적용한다.

여행방은 10일, 정규화된 상태에서 지역 블록 60개까지다. 서버가 커밋한 뒤 방 토픽에 `PROPOSAL_OP` 또는 `PROPOSALS_CHANGED`를 보낸다. 재접속 및 편집 거절 뒤에는 스냅샷을 다시 읽는다. 기존 오류 응답의 `message`를 사용자에게 표시한다.

## 여행방 (F119, 7단계)

링크로 초대한 친구와 한 방에서 대화·날짜 맞추기·찜·할 일·예산을 함께 한다. **쓰기는 모두 REST** 이고, 서버가 DB 에 저장(커밋)한 **뒤에** 방 구독자에게 실시간 이벤트를 보낸다. 초대 미리보기 GET(`GET /api/rooms/join/{token}`)을 제외한 모든 여행방 API(`/api/rooms/**`)는 🔒 로그인 필수(비로그인 401)이며 방 권한은 서비스가 판단한다. 방 인원은 최대 20명(방장 포함), 한 사람이 방장인 방은 최대 20개.

- 권한 : **멤버** = 방에 들어온 사람(방장·공동 방장·편집자), **공동 방장**(`MANAGER`) = 방장이 권한을 허락한 멤버(방장과 거의 같은 권한: 날짜 범위·여행 날짜·1인 예산, 계획안 확정·확정 풀기, 방 이름, 초대 링크 재발급, 일반 멤버 내보내기, 권한 요청 수락·거절, 공동 방장 직접 지정), **방장**(`OWNER`) = 방 만든 사람(위 전부 + 방 삭제·방장 넘기기·공동 방장 해제·방장/공동 방장 내보내기는 방장만). 방이 없거나 멤버가 아니면 둘 다 같은 403 `들어갈 수 없는 방이에요.` (방의 존재를 드러내지 않는다)
- 방 `status` 는 `PLANNING`(7단계엔 항상) · `CONFIRMED`(8단계). 확정된 방은 대화·할 일 말고는 `409 확정된 방이라 바꿀 수 없어요.`

### 방·멤버·초대 (`RoomRestController`)

| Method | URL | 요청 → 응답 | 권한 |
|---|---|---|---|
| POST | `/api/rooms` | `{ title }` → 201 `RoomSnapshot` (만든 사람이 방장) | 🔒 |
| GET | `/api/rooms` | → `[RoomSummary]` (최근 활동 순, 새 소식 표시 포함) | 🔒 |
| GET | `/api/rooms/{id}` | → `RoomSnapshot` (방 전체 상태, 보면 "마지막으로 본 시각" 갱신) | 멤버 |
| PATCH | `/api/rooms/{id}` | `{ title }` → `{ message }` | 방장·공동 방장 |
| DELETE | `/api/rooms/{id}` | → `{ message }` (대화·찜·할 일 모두 삭제) | 방장 |
| POST | `/api/rooms/{id}/invite-token` | → `{ inviteToken }` 초대 링크 다시 만들기 (예전 링크는 못 씀) | 방장·공동 방장 |
| GET | `/api/rooms/join/{token}` | → `JoinPreview` 초대 링크 미리보기. 비로그인도 가능(`alreadyMember=false`, `roomId=null`) | 공개 |
| POST | `/api/rooms/join/{token}` | → `{ roomId }` 편집자로 입장 (이미 멤버면 그대로 `roomId`) | 🔒 |
| DELETE | `/api/rooms/{id}/members/{userId}` | → `{ message }` — 본인 id 면 **나가기**, 남의 id 면 **내보내기** (공동 방장은 일반 멤버만, 방장·공동 방장은 방장만 내보낼 수 있음) | 멤버 / 방장·공동 방장 |
| POST | `/api/rooms/{id}/owner` | `{ userId }` → `{ message }` 방장 넘기기 (예전 방장은 편집자) | 방장 |
| POST | `/api/rooms/{id}/members` | `{ userId }` → `MemberInfo` **친구 바로 넣기** (링크 없이 편집자로). 친구가 아니면 `403`, 이미 멤버·방이 꽉 참이면 `409`. 대화에 "A님이 B님을 초대했어요", 이벤트 `MEMBER_JOINED` | 멤버 |

- 초대 링크 : `/rooms/join/{token}`. 토큰은 32바이트 난수(base64url 43자). 스냅샷의 `inviteToken` 으로 멤버에게만 내려가며 로그·오류 메시지에는 쓰지 않는다.
- 나가기 : 방장은 다른 멤버가 있으면 `400 방장은 방장을 넘긴 뒤 나갈 수 있어요.`, 혼자 남았으면 나가면서 방이 삭제된다. 나가거나 내보내지면 가능한 날·👍 은 지우고 맡은 할 일은 담당자가 비며, 남긴 대화·찜·할 일은 남는다.
- 회원 탈퇴(`DELETE /api/members/me`) 때도 같은 정리가 먼저 일어난다 : 방장이면 가장 먼저 들어온 멤버에게 넘기고, 혼자면 방 삭제.

### 대화·날짜·예산 (`RoomActivityRestController`)

| Method | URL | 요청 → 응답 | 권한 |
|---|---|---|---|
| GET | `/api/rooms/{id}/messages?before={messageId}` | → `{ messages:[RoomMessage 오래된→최신], hasMore }` 50개씩, `before` 없으면 최신부터 | 멤버 |
| POST | `/api/rooms/{id}/messages` | `{ content }` → 201 `RoomMessage` | 멤버 |
| PUT | `/api/rooms/{id}/date-window` | `{ start, end }` → `{ start, end, availability, tripStart, tripEnd }` 날짜 후보 기간 | 방장·공동 방장 |
| PUT | `/api/rooms/{id}/my-dates` | `{ days:["2026-12-20", …] }` → `{ userId, days }` 내가 갈 수 있는 날 (통째로 교체) | 멤버 |
| PUT | `/api/rooms/{id}/trip-dates` | `{ start, end }` → `{ tripStart, tripEnd }` 여행 날짜 정하기. 둘 다 `null` 이면 해제 | 방장·공동 방장 |
| PUT | `/api/rooms/{id}/budget` | `{ budgetPerPerson }` → `{ budgetPerPerson }` (`null` = 미정) | 방장·공동 방장 |

### 권한 요청·공동 방장·재촉 (`RoomPermissionController`)

| Method | URL | 요청 → 응답 | 권한 |
|---|---|---|---|
| POST | `/api/rooms/{id}/permission-requests` | → 201 `RoomPermissionRequest` 공동 방장 권한 요청 (이미 대기 중이면 409, 방장·공동 방장은 400). 시스템 메시지 + `PERMISSION_REQUESTED` 이벤트 | 편집자 |
| GET | `/api/rooms/{id}/permission-requests` | → `[RoomPermissionRequest]` 대기 중인 권한 요청 목록(요청자 이름 포함) | 방장·공동 방장 |
| GET | `/api/rooms/{id}/permission-requests/me` | → `{ pending }` 내가 보낸 대기 요청 여부 | 멤버 |
| POST | `/api/rooms/{id}/permission-requests/{rid}/approve` | → `{ message, userId, role: "MANAGER" }` 권한 승인 (역할 `MANAGER`, 시스템 메시지 + `ROLE_CHANGED`·`PERMISSION_DECIDED` 이벤트) | 방장·공동 방장 |
| POST | `/api/rooms/{id}/permission-requests/{rid}/reject` | → `{ message }` 권한 거절 (시스템 메시지 + `PERMISSION_DECIDED` 이벤트) | 방장·공동 방장 |
| POST | `/api/rooms/{id}/managers/{userId}` | → `{ message, userId, role: "MANAGER" }` 요청 없이 같은 방 **편집자**를 공동 방장으로 직접 지정. 대상이 이미 공동 방장이면 409, 자기 자신·방장이면 400, 방 멤버가 아니면 404. 대기 중인 권한 요청이 있으면 함께 승인 처리. 시스템 메시지 + 알림 + `ROLE_CHANGED`(·`PERMISSION_DECIDED`) 이벤트 | 방장·공동 방장 |
| DELETE | `/api/rooms/{id}/managers/{userId}` | → `{ message, userId, role: "EDITOR" }` 공동 방장 해제 (`ROLE_CHANGED` 이벤트) | 방장만 |
| POST | `/api/rooms/{id}/nudges` | `{ topic: "DATES"\|"BUDGET"\|"CONFIRM"\|"TASTE" }` → `{ message, cooldownSeconds }` 재촉 시스템 메시지 전송. 방장이 누르면 400, 같은 사람·같은 방·같은 topic 30분 내 재요청 429(남은 분 안내) | 멤버(방장 제외) |
| GET | `/api/rooms/{id}/nudges/cooldown` | → `{ [topic]: remainingSeconds }` 현재 사용자의 재촉 항목별 남은 대기 시간(초) | 멤버 |

### 찜·할 일 (`RoomActivityRestController`)

| Method | URL | 요청 → 응답 | 권한 |
|---|---|---|---|
| POST | `/api/rooms/{id}/wishes` | `{ attractionNo, memo? }` → 201 `RoomWish` | 멤버 |
| PATCH | `/api/rooms/{id}/wishes/{wishId}` | `{ memo }` → `RoomWish` (찜 메모 추가·수정·삭제, `WISH_UPDATED` 이벤트) | 멤버 |
| DELETE | `/api/rooms/{id}/wishes/{wishId}` | → `{ message }` | 멤버 |
| PUT | `/api/rooms/{id}/wishes/{wishId}/like` | → `RoomWish` 👍 (이미 눌렀으면 그대로, 이벤트 없음) | 멤버 |
| DELETE | `/api/rooms/{id}/wishes/{wishId}/like` | → `RoomWish` 👍 취소 | 멤버 |
| POST | `/api/rooms/{id}/tasks` | `{ title, assigneeId? }` → 201 `RoomTask` | 멤버 |
| POST | `/api/rooms/{id}/tasks/batch` | `{ titles: [string] }` → 201 `{ added: [RoomTask], skippedCount }` (중복·빈 항목 제외 후 한 번에 추가, `TASK_ADDED` 이벤트 발행) | 멤버 |
| PATCH | `/api/rooms/{id}/tasks/{taskId}` | `{ title?, assigneeId?, clearAssignee?, done? }` → `RoomTask` (보낸 값만 바꿈, 담당자를 비우려면 `clearAssignee:true`) | 멤버 |
| DELETE | `/api/rooms/{id}/tasks/{taskId}` | → `{ message }` | 멤버 |

### 응답 모양

- `RoomSnapshot` : `{ room, me:{ userId, role }, inviteToken, members:[MemberInfo], availability:{ userId:[날짜…] }, wishes:[RoomWish], tasks:[RoomTask], messages:[RoomMessage 최신 50개 오래된→최신], hasMoreMessages, viewing:{ userId: 보고 있는 계획안 번호 } }`
- `room` : `roomId, ownerId, title, status, dateWindowStart, dateWindowEnd, tripStart, tripEnd, budgetPerPerson, confirmedProposalId, createdAt, updatedAt, activityAt` (`inviteToken` 은 따로)
- `MemberInfo` : `userId, userName, role(OWNER|MANAGER|EDITOR), joinedAt, online`
- `RoomSummary` : `roomId, title, status, role, memberCount, tripStart, tripEnd, activityAt, hasNews` (`hasNews` = 한 번도 안 봤거나 마지막으로 본 뒤에 활동이 있음)
- `JoinPreview` : `{ title, ownerName, memberCount, full, alreadyMember, roomId }` (`roomId` 는 이미 멤버일 때만)
- `RoomMessage` : `messageId, roomId, userId, userName, kind(USER|SYSTEM), content, createdAt` (시스템 메시지·탈퇴한 회원은 `userId` 가 비고, 탈퇴한 회원 표시는 화면이 "탈퇴한 회원" 으로)
- `RoomWish` : `wishId, roomId, attractionNo, title, addr1, firstImage1, latitude, longitude, addedBy, addedByName, memo, likeCount, likedByMe, createdAt`
- `RoomTask` : `taskId, roomId, title, assigneeId, assigneeName, done, createdBy, createdByName, createdAt, updatedAt`
- 시스템 메시지(대화에 자동으로 남음) : 입장·나가기·내보내기·방장 바뀜·방 이름 바뀜·여행 날짜 정함/해제·예산 바뀜. 문구는 "~요" (예: `민수님이 들어왔어요`, `1인 예산을 30만 원으로 바꿨어요 — 지영`)

### 검증 한도와 오류 메시지

| 대상 | 규칙 |
|---|---|
| 방 이름 | 앞뒤 공백 제거 후 1~40자 · 방장 방 20개 · 방 인원 20명 |
| 대화 | 앞뒤 공백 제거 후 1~500자 |
| 날짜 후보 기간 | 1~92일, 시작일이 오늘 이전이면 안 됨, 기간이 줄어 여행 날짜가 밖으로 나가면 여행 날짜 해제, 기간 밖의 "가능한 날" 삭제 |
| 가능한 날 | 날짜 후보 기간이 있어야 하고 기간 안의 날짜만 (중복은 합침) |
| 여행 날짜 | 1~10일, 후보 기간이 있으면 그 안, 없으면 오늘 이후 |
| 1인 예산 | 0 ~ 10,000,000원 정수 (`null` = 미정) |
| 찜 | 방당 100개 · 같은 관광지 중복 불가 · 메모 100자 |
| 할 일 | 방당 100개 · 제목 1~60자 · 담당자는 방 멤버만 |

| 상태 | 메시지 | 언제 |
|---|---|---|
| 400 | `방 이름은 1~40자로 써 주세요.` · `대화는 1~500자로 써 주세요.` · `할 일은 1~60자로 써 주세요.` · `메모는 100자까지 쓸 수 있어요.` | 길이 검증 |
| 400 | `날짜 범위의 시작일과 종료일을 모두 골라 주세요.` · `오늘 이전 날짜는 고를 수 없어요.` · `날짜 범위는 1~92일로 정해 주세요.` | 날짜 후보 기간 |
| 400 | `먼저 방장이 날짜 범위를 정해야 해요.` · `날짜 범위 안의 날짜만 고를 수 있어요.` | 가능한 날 |
| 400 | `여행 시작일과 종료일을 모두 골라 주세요.` · `여행 날짜는 1~10일로 정해 주세요.` · `날짜 범위 안에서 골라 주세요.` | 여행 날짜 |
| 400 | `1인 예산은 0원부터 1,000만 원까지 정할 수 있어요.` | 예산 |
| 400 | `찜할 장소를 골라 주세요.` · `방 멤버만 담당자가 될 수 있어요.` · `다른 멤버를 골라 주세요.` · `방 멤버만 방장이 될 수 있어요.` · `방장은 방장을 넘긴 뒤 나갈 수 있어요.` | 그 밖의 요청 오류 |
| 401 | `로그인이 필요합니다.` | 비로그인 |
| 403 | `들어갈 수 없는 방이에요.` | 없는 방·멤버 아님 · 다른 방의 찜·할 일 id |
| 403 | `방장만 할 수 있어요.` · `방장이나 공동 방장만 할 수 있어요.` | 권한 부족 (방장 전용 / 방장·공동 방장 전용) |
| 403 | `초대 링크가 바뀌었거나 없는 방이에요.` | 틀리거나 다시 만들기 전의 초대 링크 |
| 404 | `멤버를 찾을 수 없어요.` · `관광지를 찾을 수 없어요.` | 내보낼 멤버·찜할 관광지가 없음 |
| 409 | `방은 20개까지 만들 수 있어요.` · `방이 꽉 찼어요.` · `이미 찜한 장소예요.` · `찜은 방마다 100개까지 담을 수 있어요.` · `할 일은 방마다 100개까지 만들 수 있어요.` · `확정된 방이라 바꿀 수 없어요.` | 한도·충돌 |

### 실시간 (WebSocket · STOMP)

REST 로 바꾼 내용을 같은 방 사람들에게 바로 알린다. 클라이언트가 보내는 것은 접속 중 표시(presence) 하나뿐이다.

| 항목 | 값 |
|---|---|
| 연결 | `/ws` (STOMP over WebSocket, 서버 메모리 브로커). 개발 서버(5173)는 Vite 가 `/ws` 를 8080 으로 넘긴다(`ws: true`). 개발 허용 출처는 `http://localhost:5173`, `http://localhost:8080`. 운영 허용 출처는 `APP_ORIGIN`으로 지정 |
| 구독 | `/topic/rooms/{roomId}` — 정확히 이 모양만. 와일드카드·다른 경로는 거절 |
| 보내기 | `/app/rooms/{roomId}/presence` — 본문 `{ "viewingProposalId": 3 }` 또는 `null` (지금 보는 계획안, 8단계용). 이 경로 말고 `/app/**` 로 보내는 것은 모두 거절 |
| 하트비트 | 10초 간격 |

**거절되는 경우**

- 로그인한 HTTP 세션이 없으면 연결 자체가 `401` 로 거절된다. 로그인 회원은 접속 때 연결에 복사해 두고 이후 검사는 그 값만 본다.
- 구독·presence 전송은 그 방의 **멤버**일 때만. 아니면 STOMP `ERROR` (`들어갈 수 없는 방이에요.`) 를 받는다. 없는 방 id 도 같은 결과.
- `ACK`·`BEGIN` 같은 다른 STOMP 명령은 모두 거절.
- 서버가 연결을 닫는 경우 : **내보내기·나가기**(해당 방 연결을 먼저 닫고 남은 멤버에게 이벤트 전송), **방 삭제**(이벤트를 보낸 뒤 0.3초 후 그 방 구독자 전부), **로그아웃**(그 HTTP 세션의 연결). 닫힌 뒤 다시 붙어도 그 방 구독은 멤버 검사에서 거절된다. 연결이 닫히면 `PRESENCE` 로 접속 중 표시에서도 바로 빠진다.
- 연결 목록은 서버 메모리라 서버를 여러 대로 늘리면 접속 표시·연결 닫기가 맞지 않는다 (1부는 서버 한 대 전제).

**이벤트 봉투** (구독자가 받는 메시지 본문)

```json
{ "type": "TASK_ADDED", "roomId": "…", "actor": { "userId": "ssafy", "name": "홍길동" }, "payload": { }, "at": "2026-12-01T10:20:30.123" }
```

- `actor` : 일으킨 사람. 시스템이 낸 이벤트(시스템 메시지·`PRESENCE`)는 `null`
- `payload` : **바뀐 조각의 새 상태**. 받은 쪽은 그 조각만 교체한다
- 순서 : 한 사람에게는 발행한 순서대로 도착한다. **DB 커밋이 끝난 뒤에만** 나가므로, 롤백된 요청의 이벤트는 나가지 않는다
- **재접속하면 `GET /api/rooms/{id}` 스냅샷을 다시 받아 전체를 새로 채운다** (끊긴 동안의 이벤트는 다시 보내 주지 않는다)

| type | payload | 일으키는 동작 |
|---|---|---|
| `CHAT` | `RoomMessage` (시스템 메시지는 `actor:null`) | 대화 보내기 · 시스템 메시지 |
| `MEMBER_JOINED` | `MemberInfo` | 입장 |
| `MEMBER_LEFT` | `{ userId }` | 나가기·탈퇴 (그 사람 연결은 닫힘) |
| `MEMBER_KICKED` | `{ userId }` | 내보내기. 대상 연결을 먼저 닫고, 교체한 초대 링크는 `INVITE_RESET`으로 남은 멤버에게 전송한다. 스스로 나가면 링크는 유지한다. |
| `OWNER_CHANGED` | `{ ownerId }` | 방장 넘기기·방장 탈퇴 |
| `ROOM_UPDATED` | `{ title }` | 방 이름 변경 |
| `ROOM_DELETED` | `{}` | 방 삭제·혼자 남은 방장이 나감 (잠시 뒤 연결 닫힘) |
| `INVITE_RESET` | `{ inviteToken }` | 초대 링크 다시 만들기 (구독자 = 멤버에게만 간다) |
| `DATE_WINDOW_SET` | `{ start, end, availability, tripStart, tripEnd }` | 날짜 후보 기간 변경 (잘린 가능한 날·해제된 여행 날짜 반영) |
| `MY_DATES_UPDATED` | `{ userId, days }` | 내 가능한 날 저장 |
| `TRIP_DATES_SET` | `{ tripStart, tripEnd }` (해제는 둘 다 `null`) | 여행 날짜 |
| `BUDGET_SET` | `{ budgetPerPerson }` | 1인 예산 |
| `WISH_ADDED` · `WISH_UPDATED` | `{ wish: RoomWish }` (`likedByMe` 는 항상 `false`, 받은 쪽이 자기 상태로 보정; D8 카카오 장소는 `kakaoPlaceId`·`placeSido`·`placeGugun`·`placeKind` 포함) | 찜 추가·메모 수정 |
| `WISH_REMOVED` | `{ wishId }` | 찜 빼기 |
| `WISH_LIKED` | `{ wishId, likeCount, userId, liked }` | 👍 켜기·끄기 (바뀐 경우에만) |
| `TASK_ADDED` · `TASK_UPDATED` | `{ task: RoomTask }` | 할 일 추가·수정 |
| `TASK_REMOVED` | `{ taskId }` | 할 일 삭제 |
| `EXPENSE_CHANGED` | `{ expenseId }` | 지출 기록 추가·수정·삭제 (화면이 정산 요약을 다시 받는다) |
| `PERMISSION_REQUESTED` | `{ requestId, userId, userName, status, createdAt }` | 공동 방장 권한 요청 |
| `PERMISSION_DECIDED` | `{ requestId, userId, userName, status }` | 권한 요청 승인·거절 |
| `ROLE_CHANGED` | `{ userId, userName, role }` | 공동 방장 부여·해제 |
| `PRESENCE` | `{ online:[userId…], viewing:{ userId: 계획안 번호 } }` (`actor:null`) | 구독·구독 해제·연결 끊김·presence 전송 |

## 친구 (`/api/friends`, 전부 🔒)

| Method | URL | 설명 |
|---|---|---|
| GET | `/api/friends` | `{ friends, received, sent }` 친구·받은 요청·보낸 요청 목록 |
| GET | `/api/friends/suggestions` | 같은 여행방에 있는 아직 친구가 아닌 멤버 추천(최대 10명) |
| GET | `/api/friends/search?q=` | 이름 또는 아이디로 회원 검색(최대 10명, 관리자·본인 제외, 현재 관계 `NONE\|FRIEND\|SENT\|RECEIVED` 포함) |
| POST | `/api/friends/requests` | `{ userId }` 친구 요청 (상대가 먼저 보냈으면 바로 친구) |
| POST | `/api/friends/requests/{userId}/accept` | 받은 요청 수락 |
| DELETE | `/api/friends/requests/{userId}` | 받은 요청 거절 또는 보낸 요청 취소 |
| DELETE | `/api/friends/{userId}` | 친구 끊기 |

## 여행방 지출 기록·정산 (`/api/rooms/{id}/expenses`, F2, 전부 🔒 방 멤버)

확정된 방에서도 기록·수정·삭제할 수 있다. 방당 최대 200건, 금액 1원~1억 원. `receiptPath`는 해당 방에서 올린 `/uploads/receipts/{id}/…` 경로를 받는다. 수정 시 기존 지출에 붙은 옛 경로를 유지할 수 있다. 허용되지 않는 경로는 400이다. 영수증은 접근 검사를 거치는 `receipt-image` URL로 표시한다. 영수증 읽기 모델은 환경 변수 `AI_VISION_MODEL`로 바꿀 수 있다(비우면 채팅 모델).

| Method | URL | 설명 |
|---|---|---|
| GET | `/api/rooms/{id}/expenses` | `{ totalAmount, count, perPersonAvg, budgetPerPerson, expenses, balances, transfers }` — 지출 목록, 멤버별 낸 돈·몫·차액, 최소 송금 N분의 1 정산 결과 |
| POST | `/api/rooms/{id}/expenses` | `{ payerId?, title(1~80), category(LODGING\|FOOD\|TRANSPORT\|ACTIVITY\|ETC), amount, spentDate?, memo?(~150), participantIds?, shares?, receiptPath? }` → 201 `RoomExpense`. `shares`가 있으면 직접 분배(합계 = `amount`), 없으면 `participantIds`(비우면 전체 멤버)로 N분의 1 자동 분배 |
| POST | `/api/rooms/{id}/expenses/receipt-scan` | multipart `image`(이미지 5MB 이하) → `{ receiptPath, aiRead, storeName, title, amount, spentDate, category, items:[{name,amount}], message }`. 사진의 메타데이터를 제거해 방별 폴더에 저장하고, 같은 이미지로 AI가 합계·날짜·상호·품목을 읽는다. 키가 없거나 AI 전체 한도를 넘거나 모델이 이미지를 못 받거나 15초를 넘기면 `aiRead:false`, 사진 경로만 돌려주고 `message`로 직접 입력을 안내한다. 이미지가 아니면 400, 방 멤버가 아니면 403 |
| GET | `/api/rooms/{id}/expenses/receipt-image?path=` | URL 인코딩한 `receiptPath`를 보낸다. 방 멤버에게 해당 방 사진 또는 해당 방 지출에 붙은 옛 사진을 이미지 타입과 `Cache-Control: private, no-store`로 제공한다. 비회원·다른 방·없는 파일·잘못된 경로는 404 |
| PATCH | `/api/rooms/{id}/expenses/{expenseId}` | 지출 기록 수정 → `RoomExpense`. `receiptPath`는 생략하면 유지, 빈 문자열이면 제거, 값이면 교체. 다른 지출에서 쓰지 않는 이전 파일은 커밋 뒤 정리한다. |
| DELETE | `/api/rooms/{id}/expenses/{expenseId}` | 지출 기록 삭제 → `{ message }`. 다른 지출에서 쓰지 않는 영수증은 커밋 뒤 정리한다. 방을 삭제하면 방의 영수증도 같은 규칙으로 정리한다. |

- `POST /api/rooms/{id}/wishes` (D8 확장): 기존 `{ attractionNo, memo? }` 외에 `{ kakaoPlaceId, placeName, placeAddr?, placeLat?, placeLng?, placeSido?, placeGugun?, placeKind?, memo? }`로 관광지 DB에 없는 카카오 장소도 직접 찜할 수 있다.
- 관광지 찜 응답의 `RoomWish.contentId`는 관광공사 콘텐츠 ID다. 카카오 장소의 이 필드는 `null`이다.
- 지출 등록·수정의 `amount`는 1~100,000,000의 정수 원금이다. 직접 분배의 `shares`도 정수 원 단위이며 소수 입력은 400으로 거부한다.

## 개인 찜 폴더 (`/api/bookmarks`, F7·D8, 전부 🔒)

회원당 폴더 최대 20개(기본 폴더 `기본 찜` 자동 생성·삭제 불가), 찜 장소 최대 200건.

| Method | URL | 설명 |
|---|---|---|
| GET | `/api/bookmarks/folders` | 내 찜 폴더 목록 `[{ folderId, name, isDefault, itemCount, createdAt }]` |
| POST | `/api/bookmarks/folders` | `{ name(1~40) }` → 201 `BookmarkFolder` (중복 이름 409) |
| PATCH | `/api/bookmarks/folders/{folderId}` | `{ name(1~40) }` → `BookmarkFolder` |
| DELETE | `/api/bookmarks/folders/{folderId}` | 폴더와 담긴 찜 삭제 (기본 폴더는 400) |
| GET | `/api/bookmarks?folderId=&targetType=` | 내 찜 목록 (`targetType`: `ATTRACTION\|HOTPLACE\|KAKAO`). 관광지·핫플·카카오 장소가 공통 형태(`title, addr, image, lat, lng, sidoCode, gugunCode, memo`)로 반환 |
| POST | `/api/bookmarks` | `{ folderId?, targetType?, attractionNo?, hotplaceId?, kakaoPlaceId?, placeName?, placeAddr?, placeLat?, placeLng?, placeSido?, placeGugun?, placeKind?, memo? }` → 201 `BookmarkItem` (`folderId` 생략 시 기본 폴더, 같은 폴더 중복 409) |
| PATCH | `/api/bookmarks/{bookmarkId}` | `{ folderId?, memo? }` 폴더 이동·메모 수정 → `BookmarkItem` |
| DELETE | `/api/bookmarks/{bookmarkId}` | 찜 삭제 → `{ message }` |

## 인앱 알림 센터 (`/api/notifications`, F8·D7, 전부 🔒)

친구 요청·수락, 여행방 초대·권한 요청·결정·재촉, QnA 답변, 내 글 댓글이 발생할 때 DB에 저장되고, 헤더 배지가 페이지 이동 및 60초 주기로 안 읽은 개수를 조회한다.

| Method | URL | 설명 |
|---|---|---|
| GET | `/api/notifications/unread-count` | `{ count }` 안 읽은 알림 개수 |
| GET | `/api/notifications?unreadOnly=false&limit=30` | `{ items: [{ notificationId, type, title, body, link, actorId, read, createdAt }], unreadCount }` (최대 50건) |
| PATCH | `/api/notifications/{id}/read` | 단건 읽음 처리 → `{ unreadCount }` |
| POST | `/api/notifications/read-all` | 모두 읽음 처리 → `{ unreadCount: 0 }` |
| DELETE | `/api/notifications/{id}` | 알림 1건 삭제 → `{ unreadCount }` |

## 입력 규칙

- 아이디 : 영문 소문자·숫자 4~20자 · 비밀번호 : 8자 이상, SHA-256 해시로 저장 (`PasswordUtil`, MySQL `SHA2(pw, 256)` 과 같은 값)
- 이메일 : (email_id, email_domain) 조합이 유일
- 외부 API 키 : 환경변수 `OPENWEATHER_KEY`, `DATA_GO_KR_KEY` (서버에서만 사용, 클라이언트에 노출하지 않음)
