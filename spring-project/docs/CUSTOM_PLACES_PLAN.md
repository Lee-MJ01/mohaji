# 3단계 설계안 — 직접 고른 위치 · 출발지·귀가지

> 상태: **설계 v0.2 (2026-12-04)** — 7절 결정 반영, 3-1 서버부터 구현 중, 브랜치 `feat/custom-locations`. 팀원(여행방·op 서버 적용 담당)과 맞춘 뒤 구현한다.
> 관련 문서: [ROOM_PLAN_OPS.md](ROOM_PLAN_OPS.md)(op 형식), [ROUTE_DEV_PLAN.md](ROUTE_DEV_PLAN.md)(길 최적화 진행표)

## 0. 왜 하나 — 지금 안 되는 것

| 지금 | 원인 |
| --- | --- |
| 관광지 DB에 없는 숙소·식당·친구 집을 계획에 못 넣음 | `plan_items.attraction_no NOT NULL` + 관광지 FK |
| 지도에서 "여기"를 찍어 넣을 수 없음 | 위치는 항상 관광지에서 옴 |
| 여행 출발지(집·서울역)와 귀가지가 없음 | Day 1 첫 블록 앞, 마지막 Day 끝에 붙일 자리가 없음 → 첫날 이동·귀가 시간이 일정에 안 잡힘 |
| Day 2부터 "숙소에서 출발"은 전날 마지막 장소가 **관광지 DB의 숙박(32)** 일 때만 | 숙소를 직접 넣을 수 없으니 대부분 비어 있음 |

## 1. 범위 — 두 단계로 나눠 각각 MR

| 단계 | 내용 | DB | op |
| --- | --- | --- | --- |
| **3-1 직접 고른 위치** | 카카오 장소 검색 · 지도 찍기로 장소/숙소 추가 | 17번: `plan_items` 열 추가 | `ADD_ITEM` 의 `item` 모양 확장 |
| **3-2 출발지·귀가지** | 계획에 출발지·귀가지, 첫날 출발 → 첫 블록 / 마지막 블록 → 귀가 교통편 | 18번: `plans` 열 + `plan_transits` 귀가 행 | 새 op `SET_ENDPOINT`, `SET_TRANSIT` 귀가 키 |

3-1만으로도 "숙소 직접 넣기 → 다음 날 숙소에서 출발"이 해결된다. 3-2는 3-1의 위치 모양을 그대로 쓴다.

**하지 않는 것**: 여행방 찜 목록(`room_wishes`)에 직접 고른 위치 넣기, 지도에 경로 선 그리기, Day 중간 숙소를 "숙소 칸"으로 따로 두기(숙소도 그냥 장소 하나 — 지금 방식 유지).

## 2. 위치(Place) 모양 — 한 번 정하면 3-1·3-2가 같이 씀

```jsonc
// 직접 고른 위치 (관광지가 아닌 것)
{
  "name": "해운대 OO호텔",          // 1~100자, 사용자가 고칠 수 있음
  "addr": "부산 해운대구 …",        // 없을 수 있음
  "lat": 35.1587, "lng": 129.1604,
  "sidoCode": 6, "gugunCode": 16,    // 관광지와 같은 코드 체계(sidos·guguns) — 블록 지역 키 계산용
  "kind": "PLACE" | "HOTEL" | "HOME",// HOTEL = 숙소(다음 날 출발 기준), HOME = 출발지·귀가지
  "kakaoId": "12345678" | null       // 카카오 장소 ID (지도 찍기면 null) — 카카오맵 링크용
}
```

- **지역 코드는 위치를 만들 때 서버가 한 번 계산**해 준다(아래 4절 API). op 적용 때는 외부 API를 부르지 않는다는 규칙([ROOM_PLAN_OPS.md](ROOM_PLAN_OPS.md) 7절)을 지키기 위해서다. op 를 받은 서버는 코드가 실제 있는지만 확인한다(틀리게 보내도 블록이 엉뚱한 지역에 생길 뿐 다른 사람 데이터는 못 건드림).
- 카카오 주소의 시·도/시·군·구 **이름 → 코드**는 `sidos`·`guguns` 이름으로 맞춘다("부산광역시"·"부산" 같은 표기 차이는 정규화, 세종처럼 구군이 없으면 `gugunCode = null`). 못 맞추면 가장 가까운 관광지의 코드를 쓴다.

## 3. 3-1 직접 고른 위치

### 3-1-1 DB (17_custom_places.sql)

```sql
ALTER TABLE plan_items
  MODIFY attraction_no INT NULL COMMENT '관광지 (직접 고른 위치면 NULL)',
  ADD COLUMN place_name  VARCHAR(100) NULL COMMENT '직접 고른 위치 이름' AFTER attraction_no,
  ADD COLUMN place_addr  VARCHAR(200) NULL AFTER place_name,
  ADD COLUMN place_lat   DOUBLE       NULL AFTER place_addr,
  ADD COLUMN place_lng   DOUBLE       NULL AFTER place_lat,
  ADD COLUMN place_sido  INT          NULL AFTER place_lng,
  ADD COLUMN place_gugun INT          NULL AFTER place_sido,
  ADD COLUMN place_kind  VARCHAR(10)  NULL COMMENT 'PLACE, HOTEL' AFTER place_gugun,
  ADD COLUMN kakao_id    VARCHAR(20)  NULL AFTER place_kind,
  ADD CONSTRAINT plan_items_place_ck CHECK (
    (attraction_no IS NOT NULL AND place_name IS NULL) OR
    (attraction_no IS NULL AND place_name IS NOT NULL AND place_lat IS NOT NULL AND place_lng IS NOT NULL AND place_sido IS NOT NULL));
```

- 별도 `custom_places` 표를 두지 않고 **장소 행에 바로 넣는다**: 계획마다 따로 고치는 값이고(이름 바꾸기), 저장이 전체 교체 방식이라 표를 나누면 고아 행 정리만 늘어난다.
- 조회 SQL(`PlanItemMapper` 등)은 `JOIN attractions` → `LEFT JOIN` 으로 바꾸고 이름·좌표·지역을 `COALESCE(a.title, i.place_name)` 식으로 채운다. 관광지 "계획에 담긴 수" 집계는 `attraction_no` 가 NULL 인 행이 자연히 빠진다.

### 3-1-2 서버 API

| 메서드 | 경로 | 내용 |
| --- | --- | --- |
| GET | `/api/places/search?q=&lat=&lng=` | 카카오 키워드 검색 → 위치 목록(2절 모양 + `category`). 정확도순, `lat/lng` 를 주면 거리(m)도. 15개, 캐시 10분 |
| GET | `/api/places/reverse?lat=&lng=` | 지도 찍기 : 카카오 좌표→주소·행정구역 → `{ name(도로명·건물명 추정), addr, sidoCode, gugunCode }` |

- 둘 다 🔒 로그인(카카오 쿼터 — 기존 경로 API와 같은 정책). 비로그인 계획에서는 "로그인하면 직접 위치를 넣을 수 있어요".
- 대한민국 밖·바다 좌표는 400 "이 위치는 넣을 수 없어요".

### 3-1-3 op 변경 (팀원 확인 필요)

`ADD_ITEM.item` 은 **`attractionNo` 또는 `place` 둘 중 하나만**:

```jsonc
{ "uid": "…", "attractionNo": 125266, "stayMinutes": null, … }              // 지금과 같음
{ "uid": "…", "attractionNo": null, "place": { 2절 모양, kind ≠ HOME }, … } // 새로
```

- 지역 키는 관광지면 `areaCode·siGunGuCode`, 위치면 `place.sidoCode·gugunCode` 로 계산 — 나머지 규칙(같은 지역 블록만, 새 블록 지역은 장소에서 계산)은 그대로.
- `UPDATE_ITEM.set` 에 `placeName`(이름 고치기)만 추가. 좌표·지역은 못 바꾼다(바꾸려면 지우고 다시 넣기 — 블록 지역이 바뀌는 문제를 피함).
- 거절 : 둘 다 있거나 둘 다 없음, 이름 1~100자 아님, 좌표 범위 밖, 없는 지역 코드 → 400 `INVALID_OP`.
- 공통 케이스(cases.json) 추가 : 위치 추가(기존 블록·새 블록), 지역 다른 위치 거절, 둘 다 있는 item 거절, `placeName` 고치기.

### 3-1-4 화면

- **검색 서랍**: 관광지 결과 아래 "🔎 찾는 곳이 없나요? **카카오에서 찾기**" → 같은 검색어로 카카오 결과 목록(이름·주소·분류). 각 줄에 `＋ 담기` · `🏨 숙소로 담기`.
- **지도 찍기**: 지도 오른쪽 위 `📍 지도에서 찍기` → 커서가 십자로 → 찍으면 작은 창(이름 칸에 주소 추정값, 종류 장소/숙소) → 담기.
- **카드**: 직접 고른 위치는 이름 옆 `📍 직접` 뱃지(숙소면 `🏨`), 사진 대신 아이콘. 누르면 상세 대신 주소 + "카카오맵에서 보기" 링크(`kakaoId` 있을 때). 이름은 카드에서 바로 고침.
- **지도 핀**: 관광지 핀과 같은 모양·번호, 테두리만 점선(직접) — 예전 "지도 핀 통일" 요청과 맞춤.
- **숙소**: `kind = HOTEL` 은 관광지 숙박(32)과 똑같이 취급 → 다음 날 출발 기준(`blockAnchors`), 체류 기본값도 숙박과 같게.
- 저장·불러오기·여행방·AI 계획 담기에서 `attractionNo` 가 없을 수 있음을 처리(타입·null 검사).

## 4. 3-2 출발지·귀가지 (✅ 만든 모양 — 처음 안에서 바뀐 점은 ✎)

### 4-1 모양

```jsonc
"plan": {
  …,
  "origin":     { 2절 위치, kind: "HOME", sidoName, gugunName } | null,  // 여행 출발지 (집, 서울역 …)
  "returnMode": "SAME" | "PLACE" | "NONE",                             // ✎ 귀가 : 출발지로(기본) · returnTo 로 · 편도
  "returnTo":   { 2절 위치, kind: "HOME", sidoName, gugunName } | null   // returnMode = PLACE 일 때만
}
"transits": {
  "<여행 첫 블록 uid>": { … },   // 출발지 → 첫 블록 : 지금 있는 "블록으로 오는 교통편" 자리를 그대로 씀
  "RETURN":            { … }    // 마지막 블록 → 귀가지 : 특수 키
}
```

- ✎ 처음 안의 `returnTo: "SAME"` 문자열 대신 `returnMode` 를 따로 둔다 (위치 자리에 문자열이 섞이지 않게).
- ✎ 위치의 `sidoName·gugunName` 은 서버가 저장할 때 **DB 이름으로 채운다** (보낸 값은 안 믿음) — 화면의 블록 이름·역 찾기용.
- 출발지·귀가지가 첫·마지막 블록과 **다른 지역**이면 연결 카드가 생기고 지금의 교통편 창을 그대로 쓴다. **같은 지역**이면 교통편 없이 첫 장소까지(마지막 장소에서) 길찾기만.
- 출발지는 **블록이 있는 첫 Day**, 귀가는 **블록이 있는 마지막 Day** 에 붙는다 (앞뒤 빈 Day 는 건너뜀).
- 화면 계산 : `plan.withEndpoints(days, plan)` 가 가짜 블록(`uid` `ORIGIN`·`RETURN`, `endpoint` 표시) 또는 같은 지역 블록 맨 앞·뒤 가짜 장소(`@origin`·`@return`, 머묾 0분)를 붙인 Day 를 만들고, 연결(`prevBlock`)·구간(`buildLegs`)·일정(`buildSchedule`)·교통비·지도는 이걸로 계산한다 — 기존 규칙을 그대로 쓰려고. 저장 상태에는 안 들어간다.

### 4-2 DB (18_plan_endpoints.sql)

```sql
ALTER TABLE plans
  ADD COLUMN origin      TEXT NULL COMMENT '출발지 위치 (JSON)',
  ADD COLUMN return_mode VARCHAR(5) NOT NULL DEFAULT 'SAME' COMMENT 'SAME | PLACE | NONE',
  ADD COLUMN return_to   TEXT NULL COMMENT '귀가지 위치 (JSON, return_mode = PLACE)';
ALTER TABLE plan_transits
  MODIFY to_region_id INT NULL COMMENT '도착 지역 블록 (NULL = 귀가)';
```

- 위치는 계획당 2개뿐이고 조회 조건에 안 쓰므로 `leg_choice` 처럼 JSON 문자열.
- 귀가 교통편은 `to_region_id IS NULL` 행 하나(요청의 `returnTransit` 하나만 받으므로 계획당 1개). 유니크 인덱스는 NULL 을 여러 개 허용하므로 DB가 막아 주지는 않는다.
- 저장 검증 : 첫 블록(`toRegionIdx: 0`) 교통편은 출발지가 있을 때만, `returnTransit` 은 귀가지가 있을 때만 (아니면 400).

### 4-3 op

| type | 필드 | 뜻 |
| --- | --- | --- |
| `SET_ENDPOINT` (새) | `which: "ORIGIN"`, `place`(위치 또는 `null`) | 출발지 설정·삭제 |
| | `which: "RETURN"`, `mode`(`SAME`·`PLACE`·`NONE`), `place`(`PLACE` 일 때 필수) | 귀가 방식·귀가지 |
| `SET_TRANSIT` | `toBlockUid: "RETURN"` 허용 | 귀가 교통편 — 귀가지가 없거나 블록이 하나도 없으면 `TARGET_GONE` |

- 위치 검사는 `ADD_ITEM.place` 와 같고(이름 1~100자 · 국내 좌표 · 시도 코드) 종류는 `HOME` 으로 맞춘다. 이름 앞뒤 공백은 다듬는다.
- ✎ 출발지·귀가지를 바꿔도 **교통편은 지우지 않는다** — 지역이 바뀌면 연결 카드가 "다시 선택 필요"(stale) 로 알린다. 출발지를 지우면 첫 블록 교통편은 남지만 연결 카드가 없어 저장 때 빠진다.
- 적용 후 정리(ROOM_PLAN_OPS 5절)에 한 줄 : **블록이 하나도 없거나 귀가지가 없으면 `transits.RETURN` 삭제**.
- 전송 모양(`toWire`)은 출발지·귀가지를 정했을 때만 `plan` 안에 `origin·returnMode·returnTo` 를 싣는다 (기본값이면 생략 — 기존 케이스 그대로).
- 공통 케이스 27~33.

### 4-4 일정·최적화

- **시간표**: 출발지에서 Day 출발 시각에 떠난다(머묾 0분). 출발지 바로 다음이 시각 있는 편(열차·버스·항공)이면 Day 첫 블록과 같이 **그 편에 맞춰 출발지를 떠나는 시각**을 잡는다(Day 출발 시각을 직접 정했으면 늦을 때 경고). 마지막 Day 끝에 "🏁 귀가지 도착 18:02" 줄. 마지막 날 숙소는 숙박이 아니다.
- **Day 최적화** `blockAnchors(…, ends)`: 여행 첫 블록 `start` = 출발지(교통편이 없을 때), 마지막 블록 `end` = 귀가 교통편 출발역(모르면 없음) 또는 귀가지.
- **비용**: 출발·귀가 교통편 요금도 교통비 합계에 포함.
- 같은 지역 귀가 구간(마지막 장소 → 귀가지)은 계획의 `returnLegMode`·`returnLegChoice`(21번 스크립트, op `SET_RETURN_LEG`)로 고른다 — 귀가지는 장소 행이 없어 계획에 둔다. 출발지 → 첫 장소는 첫 장소의 `legChoice` 로 고를 수 있다.

### 4-5 화면

- 계획 머리(예산 아래) : `🏠 출발 [우리 집]  귀가 [출발지로 ▾] [🏁 귀가지]`. 누르면 고르기 창 — 카카오 검색 · 📍 지도에서 찍기(찍고 돌아와 이름 확인) · 최근 고른 곳 3개(이 기기 `localStorage`). 이름은 다듬어 정한다("우리 집"). 로그인만.
- 출발 Day 맨 위 "🏠 우리 집 출발 · 06:55", 귀가 Day 맨 아래 연결 카드(다른 지역) + "🏁 우리 집 도착 · 18:02". 지도에는 🏠 핀, 경로선도 이어진다. 읽기 화면도 같게. 시간표 보기에는 끌 수 없는 "🏠 출발 · 09:00"·"🏠 귀가 · 18:02 도착" 줄.

### 4-6 개인정보 (✎ 추가)

출발지·귀가지는 집 주소일 수 있다.
- **남이 보는 조회**(공개 계획) : 서버가 `origin·returnTo`, 귀가 교통편, 첫 블록으로 오는 교통편(역까지 가는 길에 출발지 좌표), 첫 장소의 고른 경로(출발지 → 첫 장소)를 빼고 준다.
- **남의 계획 복사** : 위 값들을 가져오지 않는다 (내 계획 복사는 그대로).

## 5. 팀원과 맞출 것 (op 서버 적용 담당)

1. `ADD_ITEM.item` 에 `place` 추가, `attractionNo` nullable — 서버 적용기의 장소 검증·지역 키 계산에 반영.
2. `UPDATE_ITEM.set.placeName` 추가.
3. 새 op `SET_ENDPOINT`, `SET_TRANSIT` 의 `"RETURN"` 키, 적용 후 정리 규칙 1줄 (4-3).
4. cases.json 케이스 추가(위 3-1-3, 4-3) — 화면·서버가 같은 파일로 검증.
5. DB 17·18번 스크립트 실행 순서, `PlanItemMapper` 의 `JOIN → LEFT JOIN`(충돌 가능 파일: `PlanItemMapper.xml`, `PlanServiceImpl`, `planOps.js`).
6. 여행방 찜(`room_wishes`)은 이번에 관광지만 유지 — 직접 위치 찜이 필요하면 다음에.

## 6. 진행 순서 (커밋은 묶어서)

1. ✅ 3-1 서버 (2026-12-04) : 17번 스크립트, Place 검색·역지오코딩 API(+이름→코드 매핑, 캐시), 매퍼 LEFT JOIN, 저장·조회, 테스트
2. ✅ 3-1 화면 (2026-12-04) : `planOps` item 확장 + cases.json, 검색 서랍 카카오 결과, 지도 찍기, 카드·핀·숙소 처리, Playwright 확인 → **MR 1**
3. ✅ 3-2 서버·화면 (2026-12-04) : 18번 스크립트, `SET_ENDPOINT`·`RETURN`, 출발·귀가 카드와 교통편, 시간표·최적화·비용, 남에게 숨김 → **MR 2**
4. ✅ 3-2 남은 부분 (2026-12-08) : 시간표 보기 🏠 출발·귀가 줄, 같은 지역 귀가 구간 이동 방법 고르기(21번 스크립트, `SET_RETURN_LEG`)

## 7. 정한 것 (2026-12-04, 사용자)

- 지도 찍기·카카오 검색은 **로그인한 사람만** (카카오 쿼터)
- 귀가지 기본값은 **출발지와 같음** (`returnMode: "SAME"`)
- 카카오 검색은 검색 서랍 **관광지 결과 아래 "카카오에서 찾기" 버튼** (관광지 데이터가 먼저)
