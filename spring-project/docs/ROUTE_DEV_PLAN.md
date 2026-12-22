# EnjoyTrip 길 최적화 개발 계획서 (로드맵 2 — 길 최적화)

> 작성일 2026-11-30 · 브랜치 `feat/route-region` → 이후 `feat/route-optimize`, `feat/transit`
> **전제 : 조회수(2단계)·관리자 분리·AI 도우미 2.0 까지 끝난 상태** (`09_ai_chat.sql` 까지 실행된 DB)
> DB 스크립트 번호 : 처음엔 08·09 였으나 master 에 `08_admin`·`09_ai_chat` 이 먼저 들어가 **10·11** 로 바꿨다
> 이 문서와 코드가 다르면 **코드를 먼저 읽고** 코드에 맞춘다.

여행 계획 에디터에 ① **지역 블록**(도시 단위 묶음)과 ② 블록을 잇는 **도시 간 교통편 카드**(KTX·고속·시외·항공)를 넣고,
③ 블록 안 **방문 순서 최적화**와 ④ 드래그 후 **실시간 이동 시간 재계산**(자동차·대중교통·도보)을 붙인다.

---

## 0. 한눈에 보기 (확정된 결정)

| # | 항목 | 결정 |
|---|---|---|
| 1 | 계획 구조 | **Day › 지역 블록 › 장소**. 지역이 바뀌는 자리에만 **연결 카드**(교통편). 첫 출발 지역은 연결 카드 없음 |
| A | 지역 단위 | **혼합** : 특별·광역시·세종(시도코드 1~8)은 **시 단위**, 도(31~39)는 **시·군 단위** |
| B | 블록 밖 장소 추가 | "새 '경주' 블록을 만들어 추가할까요?" 확인 후 Day 끝에 새 블록 |
| C | 블록 순서가 바뀌어 연결 카드가 어긋날 때 | 카드 유지 + "⚠ 다시 선택 필요". 출발·도착 지역이 그대로면 그대로 유지 |
| D | 연결 카드 수단 | 도시 간 교통(KTX·열차 / 고속버스 / 시외버스 / 항공) + 자동차 + 대중교통(근교) |
| 2·E | 이동 수단 지정 | **3단계 상속** : 계획 기본값 → 블록(▾) → 구간 칩. **"가까우면 도보"**(800m 이하) 자동 규칙 |
| 3·G | 경로 API | **카카오로 통일** (자동차 = 카카오모빌리티, 대중교통·도보 = 카카오맵 REST). `RouteProvider` 로 감싸 두고, 샘플 구간 스파이크 후 부족하면 대중교통만 ODsay 검토 |
| 4 | 최적화 적용 | 버튼 → 즉시 반영 + **되돌리기** |
| 5·H | 고정 장소 | 블록 첫 장소 고정 + 📌 로 원하는 장소 추가 고정 + **숙소(유형 32)는 자동 📌** |
| 6 | 방문 시각 | 시각이 있는 장소는 시각 순서를 지키고 나머지만 최적화 |
| 7 | 지도 동선 | API 가 준 실제 도로·도보 경로선 (키 없으면 직선) |
| 8 | 도시 간 교통 | KTX·**고속버스**·시외버스·항공, 모든 교통편 **시간표 자세히 보기** |
| F | 시간표에서 편 고르기 | 그날 편 전체를 보여 주고 하나 고르면 시각·요금 채움. 안 고르면 "시간 미정"으로 수단만 저장 |
| 9 | 출발·도착역 | 블록 장소 위치로 가까운 역 자동 추천, 사용자가 변경 가능 |
| 10 | 교통비 | **교통비 소계를 따로 표시** + 경비 합계에 포함 |
| 11 | 키가 없을 때 | 거리 기반 **추정값**에 "추정" 표시 (프로젝트 원칙 : 키 없어도 모든 화면 동작) |
| I | 순서 | ① 지역 블록 → ② 블록 안 최적화·이동 시간 → ③ 드래그 재계산 → ④ 연결 카드·TAGO |

---

## 1. 지역 블록 (단계 ①)

### 1.1 화면

```
Day 1 · 12/20 (토)
 ┌ 📍 서울 ─────────── 🚇 대중교통 ▾ ┐
 │ 1. 경복궁                         │
 │    🚶 12분                         │   ← 구간 칩 (단계 ②)
 │ 2. 광장시장                       │
 └───────────────────────────────────┘
 🚄 KTX 15:00 서울역 → 17:40 부산역 · 59,800원 [시간표]   ← 연결 카드 (단계 ④)
 ┌ 📍 부산 ─────────── 🚗 자동차 ▾ ──┐
 │ 1. 해운대 (숙소) 📌                │
 └───────────────────────────────────┘
Day 2 · 12/21 (일)
 ┌ 📍 부산 (이어서) ──────────────────┐   ← 전날 마지막 지역과 같으면 연결 카드 없이 이어짐
```

- 블록 머리를 잡고 **블록째 드래그** (같은 Day 안 / 다른 Day 로). 장소는 **같은 지역 블록 사이에서만** 옮길 수 있다 (Sortable `put` 검사).
- 같은 지역에 다시 돌아오는 일정(서울 → 수원 → 서울)은 **같은 지역 블록을 하나 더** 만들어 표현한다.
- 장소를 담을 때 대상은 **활성 블록**(마지막으로 누른 블록, 기본은 현재 Day 의 마지막 블록).
  지역이 같으면 그 블록에, 다르면 결정 B 확인 후 새 블록. 빈 Day 에는 확인 없이 블록을 만든다.
- 검색 패널은 기본으로 **활성 블록의 시·도**로 필터한다 (사용자가 바꿀 수 있음).
- 같은 Day 에 같은 관광지는 한 번만 (기존 규칙 유지).

### 1.2 지역 키

```
regionKey(areaCode, siGunGuCode) = areaCode <= 8 ? "areaCode"          // 서울·부산·…·세종 : 시 단위
                                                 : "areaCode-siGunGuCode" // 도 : 시·군 단위
```
- 이름 : 시 단위는 `sidos.sido_name`, 시·군 단위는 `guguns.gugun_name` (예 "경주시").
- 서버 `RegionKey` 와 프론트 `regionKey()` 가 **같은 규칙**을 쓴다 (테스트로 고정).

### 1.3 DB (`10_plan_regions.sql`)

```sql
ALTER TABLE plans
  ADD COLUMN default_mode VARCHAR(10) NOT NULL DEFAULT 'TRANSIT' COMMENT 'CAR, TRANSIT, WALK',
  ADD COLUMN auto_walk    TINYINT(1)  NOT NULL DEFAULT 1        COMMENT '가까운 구간은 도보';

CREATE TABLE plan_regions (            -- 지역 블록
  region_id   INT AUTO_INCREMENT PRIMARY KEY,
  plan_id     INT NOT NULL,
  day_no      INT NOT NULL,
  seq         INT NOT NULL,            -- Day 안 블록 순서
  sido_code   INT NOT NULL,
  gugun_code  INT NULL,                -- 시 단위 지역이면 NULL
  mode        VARCHAR(10) NULL,        -- NULL = 계획 기본값 상속
  UNIQUE (plan_id, day_no, seq), FK plan_id → plans ON DELETE CASCADE
);

ALTER TABLE plan_items
  ADD COLUMN region_id INT NULL,       -- FK → plan_regions ON DELETE CASCADE
  ADD COLUMN pinned    TINYINT(1) NOT NULL DEFAULT 0,   -- 최적화 때 고정 (단계 ②)
  ADD COLUMN leg_mode  VARCHAR(10) NULL;                -- 앞 장소 → 이 장소 구간 수단 (NULL = 블록 상속, 단계 ②)
```

- `plan_items.day_no`·`seq`(Day 안 전체 순서)는 **그대로 둔다** — 목록 요약·AI 도구·기존 쿼리가 그대로 동작한다.
- **기존 계획 이관은 SQL 로 하지 않는다.** `region_id` 가 없는 계획을 읽으면 서버가 같은 Day 안 **연속한 같은 지역 장소**를 묶어
  가상 블록을 만들어 돌려주고(`RegionGrouper`), 에디터에서 저장하면 실제 블록으로 저장된다.
  `POST /api/plans/{id}/items`(상세 화면 "계획에 담기")도 같은 규칙으로 마지막 Day 의 마지막 블록에 붙이거나 새 블록을 만든다.

### 1.4 API (기존 엔드포인트 확장, 하위 호환)

`GET /api/plans/{id}` 응답에 `regions` 추가, 각 장소에 `regionIdx`·`pinned`·`legMode`·`areaCode`·`siGunGuCode` 추가.

```json
{
  "plan": { "...": "...", "defaultMode": "TRANSIT", "autoWalk": true },
  "regions": [ { "dayNo": 1, "seq": 1, "sidoCode": 1, "gugunCode": null, "name": "서울", "mode": null } ],
  "items":   [ { "dayNo": 1, "seq": 1, "regionIdx": 0, "attractionNo": 123, "pinned": false, "legMode": null, "...": "..." } ],
  "mine": true
}
```

`POST/PUT /api/plans` 요청도 같은 모양 (`regions[]` + `items[].regionIdx`). `regions` 가 비어 있으면 서버가 자동으로 묶는다(예전 클라이언트 호환).

검증 (400) : 모드 값은 `CAR|TRANSIT|WALK`, `regionIdx` 범위, 블록과 장소의 `dayNo` 일치, **장소의 실제 지역 = 블록 지역**("지역 블록과 다른 지역의 장소가 있어요."), 블록 60개까지.

---

## 진행 상황

| 단계 | 상태 |
|---|---|
| ① 지역 블록 | ✅ 10_plan_regions.sql · 블록 검증·자동 묶기 · 에디터 블록 드래그 |
| ② 최적화·이동 시간 | ✅ `/api/routes/legs`·`/optimize`, 구간 칩(수단 변경), 📌·숙소 자동 고정, 되돌리기, 지도 실제 경로선, `.env` 자동 읽기 |
| ③ 드래그 재계산 | 🔶 ②에서 기본 동작 포함 (추정값 즉시 → 300ms 디바운스 → 모르는 구간만 요청 → 이전 요청 취소). 남은 것 : 실제 키로 체감 확인·튜닝, 보기 화면 구간 표시 |
| ⑤ 역까지 가는 길·일정 | ✅ 교통편 고를 때 역 좌표(카카오 키워드 검색) 저장 → 앞 장소(전날 숙소)→출발역·도착역→첫 장소 구간 · 하루 시작 시각 + 유형별 기본 체류(관광지 90·음식점 60·축제 120분 …) 로 도착 시각 계산, 방문 시각 = 도착 고정, 교통편 출발 시각에서 "떠날 시각"·지역 여유 시간 역산 |
| ⑥ 이동 방법 고르기 | ✅ 구간 칩·역까지 가는 길을 누르면 "이동 방법" 패널 : 수단 탭(시간 비교) → 대중교통 후보(노선·정류장·환승·요금·걷기, 정렬·필터, 3개 + 더 보기 10개) / 자동차(추천·최단 시간·최단 거리, 택시 요금) / 도보(3가지) → 고르면 칩·일정·요금 반영, 마우스 올리면 지도에 미리보기, "자동" 으로 되돌리기, 12_leg_choice.sql 저장, 모바일은 아래 시트 |
| ⑦ 공항·역 위치 보강 | ✅ 공항 15곳 내장 좌표, 카카오 재시도, 에디터를 열 때 빠진 좌표 다시 찾기·"다시 찾기" 버튼, 지도에 🚉🚌✈️ 핀·동선이 역을 지나도록, 장소 검색 패널은 오른쪽 책갈피를 누르거나 좌우로 끌어 밀어 넣고 당겨 빼는 서랍(SearchDock) |
| ⑯ 3-1 직접 고른 위치 (서버) | ✅ 17_custom_places.sql(plan_items 위치 열·CHECK), 장소는 관광지 또는 `place`, `/api/places/search`(카카오 키워드)·`/reverse`(지도 찍기) — 카카오 주소 → 시도·구군 코드(이름표·guguns·가까운 관광지), 숙소는 contentTypeId 32 로 돌려줌. 화면 : 검색 서랍 관광지 결과 아래 "카카오에서 찾기"(＋ 담기·🏨/📍 종류 바꿔 담기, 결과 핀), 🗺 "📍 지도에서 찍기"(찍으면 이름·종류 확인 창), 카드 📍/🏨 아이콘·"직접" 뱃지·펼치면 이름 고치기·주소·카카오맵 링크, 점선 번호 핀, 읽기 화면도. op `ADD_ITEM.item.place`·`UPDATE_ITEM.placeName` + 공통 케이스 21~26. 비로그인은 안내만 (설계 `CUSTOM_PLACES_PLAN.md`) |
| ⑰ 3-2 출발지·귀가지 | ✅ 18_plan_endpoints.sql(plans origin·return_mode·return_to, 귀가 교통편 = to_region_id NULL). 계획 머리 `🏠 출발 · 귀가 [출발지로·다른 곳·편도]` — 카카오 검색·지도 찍기·최근 3곳. 화면은 `withEndpoints` 로 가짜 블록·장소를 붙여 기존 연결 카드·교통편 창·구간·시간표·교통비·Day 최적화를 그대로 씀(시각 있는 편이면 그 편에 맞춰 집을 나섬), 🏠 핀. op `SET_ENDPOINT`·`SET_TRANSIT RETURN` + 공통 케이스 27~33. 남이 보는 조회·남의 계획 복사에서는 출발지 관련 값을 뺀다 (설계 `CUSTOM_PLACES_PLAN.md` 4절) |
| ⑮ 버스 노선 찾기 · 이동 경로 설명 | ✅ 고속·시외버스가 잘 안 뜨던 원인 : ① TAGO 가 한 터미널을 같은 이름의 ID 여러 개로 나누고(동대구 7·진주 2) 노선은 일부 ID 에만 있음 ② 자동으로 고른 터미널 쌍에 직행이 없음(서울→전주는 센트럴시티) ③ 시외버스 데이터는 전라·경남 위주. → 같은 이름 ID 를 모두 물어 합치고, `/api/transit/routes` 로 편이 있는 쌍을 찾아 자동 선택·칩으로 보여 줌(없으면 이유 안내), 방위+지역(동대구) 터미널 순위 올림, TAGO 초당 한도(429) 때문에 호출 간격 150ms·1회 재시도. 자동차·대중교통 탭 : 경로 후보 + "어떻게 가나요"(자동차 = 지나는 큰 도로, 대중교통 = 타는 것·정류장), 먼 구간 대중교통 결과 없음 안내, 저장하면 연결 카드에 경로 요약. 이후 글 위주 설명을 **길찾기 카드(RouteJourney)** 로 바꿈 : 후보마다 시간·환승·도보·요금 + 수단 색 막대(지하철 노선색·버스 종류색·도보 점선·도로), 고른 카드는 세로 노선도(출발 → 타기 → N정거장 → 내리기/갈아타기 → 도착), 후보가 많으면 목록 안 스크롤. 블록 안 "이동 방법" 후보에도 같은 색 막대 |
| ⑭ 사용 중 발견 문제 수정 | ✅ 검색 패널 20곳만 → `N곳 중 M곳`·`더 보기`·'블록에서 가까운 순'(`nearLat`·`nearLng`) · 장소 세부 설정 `▾/▴`·`▴ 접기`·Esc · 장소 정보 창 가로 잘림(그리드 칸 폭) → 검색 서랍 안 검색 창 자리에 같은 크기로 겹쳐 뜸(`← 검색 결과`·Esc 로 결과 그대로 돌아감, 좁은 화면은 아래 시트, 확대 버튼은 오른쪽 아래) · 고속버스 자정 도착 `…2400` 을 못 읽어 시간표 전체가 500 이던 문제(→ 다음 날 00:00) · 고속·시외버스는 **오늘 기준 시간표**(날짜와 상관없이 오늘 배차를 그 날짜로, "실제 예매와 다를 수 있음" 안내, 고른 편은 등급 뒤 `(참고 시간표)`, 빈 결과 캐시 안 함) · 체류 시간 하나로(자유시간 합침, `시:분` 입력) · 검색 서랍 항상 열린 채 시작 · 계획 패널 최소 420px(Day 탭만 가로 스크롤) |
| ⑬ 시간표 보기 · Day 출발 · 자동 저장 | ✅ 혼합 방식 : 순서는 목록이 기준, 시각은 계산. `🕒 시간표` 보기(`PlanTimeline.vue`)에서 장소 칸 끌기 → 도착 고정(visitTime), 아래 끝 끌기 → 체류 시간(구경·식사·쉬는 시간을 한 값으로 — 따로 있던 자유시간은 합침, 목록에서는 `시:분` 입력), 🔒 고정 풀기, Day 머리 `🏨 출발` (Day 별 출발 시각, `16_day_plan.sql`). 자정을 넘는 일정은 아래로 이어지고 전날 밤 출발편은 전날 칸에 흐리게. 저장된 계획은 바꾸고 1.5초 뒤 자동 저장(`✓ 저장됨` 표시, 나갈 때 바로 저장) |
| ⑫ 편집기 화면 비율 · 핀 통일 | ✅ Day 탭 줄 오른쪽 📋 계획 크게 · ◫ 반반 · 🗺 지도 크게(목록 접음, `계획 ▸` 로 펼침), 경계 끌기·← → 키·두 번 눌러 기본, 이 기기에 기억 (`composables/useSplitLayout.js`). 목록이 720px 이상이면 Day 를 가로로 나란히. 검색 결과 핀을 여행지 찾기와 같은 유형별 핀으로 |
| ⑪ Day 전체 순서 최적화 | ✅ Day 머리 `✨ Day 최적화` : 그날 블록을 앞에서부터 차례로, 블록 앞뒤 위치(도착역·앞 블록 마지막 장소·전날 숙소 → 다음 출발역·다음 블록 첫 장소)를 `/api/routes/optimize` 의 `start`·`end` 로 넣어 최적화(앞 위치를 알면 첫 장소도 이동). 블록마다 REORDER_BLOCK, 한꺼번에 반영·되돌리기. 지역(블록) 순서는 고른 교통편 시각과 묶여 있어 바꾸지 않는다. 비용은 기존과 같은 직선거리 기반 이동 시간 추정 (`utils/route.js blockAnchors`) |
| ⑩ 편집기 op 리팩터링 | ✅ `utils/planOps.js` `applyOp`(ROOM_PLAN_OPS 4·5절 : uid 배치·거절 코드·빈 블록/합치기 + 교통편 정리), 편집기의 모든 편집이 `dispatch(op)` → `'op'` 이벤트 · 남의 op 는 `applyRemoteOp` · 공통 케이스 `src/test/resources/room-ops/cases.json` (화면 `tests/plan-ops.spec.js`) |
| ⑨ 안정 ID·계획 복사 | ✅ 14_plan_uid.sql (`plan_regions.uid`·`plan_items.uid`, 저장해도 유지), 화면이 uid 를 만들어 보내고 서버는 없을 때만 생성 · `PlanService.copy`·`copyFor`, `POST /api/plans/{id}/copy` |
| ⑧ 일정 버그 수정 | ✅ 교통편 날짜가 그 Day 와 맞지 않으면 "다시 선택 필요"(계획 날짜 변경·블록 이동) · 밤을 넘기는 교통편(전날 밤 출발 → 이날 도착)을 날짜까지 보고 계산하고 전날 일정에 떠날 시각 반영, 교통편 창 "전날 밤 출발편 보기" · 카카오 일시 실패로 추정값이 온 구간은 20초 뒤 3번까지 다시 묻기 |
| ④ 연결 카드·TAGO | ✅ 11_plan_transits.sql · `/api/transit/stations`·`timetable` · 연결 카드 + 교통편 고르기 모달(시간표 표에서 한 편 선택 / 편 없이 저장 / 근교 자동차·대중교통) · 다시 선택 필요 표시 · 교통비 경비 포함 |

## 2. 블록 안 순서 최적화 · 이동 시간 (단계 ②)

- `POST /api/routes/optimize` `{ mode, autoWalk, stops:[{lat,lng,pinned,visitTime}] }` → `{ order:[...], beforeMin, afterMin, estimated }`
- **행렬은 추정값**(직선거리 × 보정계수 ÷ 수단별 속도)으로 만든다. 카카오에는 거리 행렬 API 가 없어 n×(n−1) 호출이 필요하기 때문.
  실제 API 는 **확정된 순서의 인접 구간 n−1개**에만 호출한다.

| 수단 | 보정계수 | 속도 | 비고 |
|---|---|---|---|
| WALK | 1.25 | 4.5 km/h | |
| CAR | 1.35 | 도로 거리 구간별 누적: ~5km 25 · ~20km 40 · ~60km 70 · ~150km 90 · 그 이상 100 km/h | 주차·출발 +5분 |
| TRANSIT | 1.3 | 20km까지 18, 넘는 부분 40 km/h | 대기·환승 +8분 |

- 알고리즘 : 장소 ≤ 10 → Held-Karp DP(정확해), 그 이상 → 최근접 이웃 + 2-opt. 첫 장소·📌·숙소는 제자리 고정, 방문 시각이 있는 장소끼리는 시각 순서 유지.
- `POST /api/routes/legs` `{ legs:[{from,to,mode}] }` → 구간별 `{ minutes, meters, path[[lat,lng]], estimated }`.
  서버 `TtlCache`(구간 키 = 좌표 5자리 + 수단, 1일) + 클라이언트 Map 캐시.
- 프론트 : 장소 사이 구간 칩("🚶 12분", 누르면 수단 변경), 블록 머리 수단 ▾, 하단 "이동 2시간 10분", 블록 머리 "✨ 순서 최적화" → 즉시 반영 + 토스트 "되돌리기". 토스트의 줄어든 시간은 하단 합계와 같은 길찾기 값의 전후 차이다(추정 구간이 섞이면 "약").
- 키 : `KAKAO_REST_KEY` 하나 (카카오모빌리티 자동차 `apis-navi.kakaomobility.com/v1/directions` · 카카오맵 `dapi.kakao.com/v2/routing/publictraffic`·`walk`, 모두 `Authorization: KakaoAK {키}`). 없으면 추정값만.

## 3. 드래그 후 재계산 (단계 ③)

`onMoved` → 즉시 추정값으로 화면 갱신 → 300ms 디바운스 → **바뀐 블록의 구간만** `/api/routes/legs` →
`AbortController` 로 이전 요청 취소(늦은 응답이 최신 결과를 덮지 않게) → 실제 값·경로선으로 교체.

## 4. 연결 카드 · TAGO 교통편 (단계 ④)

- 엔드포인트 (2026-11-30 실제 키로 확인, 모두 `https://apis.data.go.kr/1613000/…`, `_type=json`, `serviceKey` 는 키를 그대로) :
  **서비스 경로에 `Service` 접미사가 없고, 오퍼레이션은 대문자 `Get…` 으로 시작한다.** 예전 `TrainInfoService/getCtyCodeList` 형태는 `NO_OPENAPI_SERVICE_ERROR`(12).

  | 수단 | 서비스 | 목록 | 시간표 | 확인한 응답 필드 |
  |---|---|---|---|---|
  | 열차 | `TrainInfo` | `GetCtyCodeList`, `GetCtyAcctoTrainSttnList(cityCode)`, `GetVhcleKndList` | `GetStrtpntAlocFndTrainInfo(depPlaceId, arrPlaceId, depPlandTime=YYYYMMDD, trainGradeCode)` | `trainno, traingradename, depplacename, arrplacename, depplandtime(yyyyMMddHHmmss), arrplandtime, adultcharge` (서울→부산 75편) |
  | 고속버스 | `ExpBusInfo` | `GetExpBusTrminlList`(457), `GetExpBusGradList` | `GetStrtpntAlocFndExpbusInfo(depTerminalId, arrTerminalId, depPlandTime, busGradeId)` | `routeId, depPlaceNm, arrPlaceNm, depPlandTime(yyyyMMddHHmm, 숫자), arrPlandTime, charge, gradeNm` |
  | 시외버스 | `SuburbsBusInfo` | `GetSuberbsBusTrminlList`(2189, `terminalNm` 검색은 0건 → 전체 목록 캐시 후 서버에서 검색) | `GetStrtpntAlocFndSuberbsBusInfo(depTerminalId, arrTerminalId)` — **당일 배차만** | `routeId, depPlandTime, arrPlandTime, charge, gradeNm` |
  | 항공 | `DmstcFlightNvgInfo` | `GetArprtList`, `GetAirmanList` | `GetFlightOpratInfoList(depAirportId, arrAirportId, depPlandTime, airlineId)` | `airlineNm, vihicleId, depAirportNm, arrAirportNm, depPlandTime, arrPlandTime, economyCharge, prestigeCharge` |

  필드 이름 대소문자가 서비스마다 다르다 (열차는 소문자). 시각은 문자열·숫자가 섞여 온다.
- `external/TagoTransitClient` → `TransitOption {mode, carrier, vehicleNo, depName, arrName, depTime, arrTime, durationMin, fare}`. 역·터미널·공항 목록은 `TtlCache` 장기 캐시, 키가 없으면 `sample/transit-*.json`.
- API : `GET /api/transit/stations?mode=&lat=&lng=`(가까운 역 추천), `GET /api/transit/timetable?mode=&from=&to=&date=`(그날 전체 편).
- DB `11_plan_transits.sql` : `plan_transits(plan_id, day_no, after_region_seq, mode, from_region, to_region, 역·편명·시각·요금 스냅샷)`.
- 화면 : 지역이 바뀌는 자리에 "＋ 이동 수단 고르기" 카드 → 수단 탭 → 시간표 표 → 선택. 교통비 소계 + 경비 합계 포함.
- TAGO 는 **시간표·요금 참고용** (잔여 좌석·예매 없음) — 화면에 안내.

---

## 5. 테스트

| 단계 | 서버 | 프론트 |
|---|---|---|
| ① | `RegionKeyTest`, `RegionGrouperTest`, `PlanServiceImplTest`(블록 검증·자동 묶기), `PlanMapperTest`(블록 저장·조회) | `plan.spec.js` : regionKey, 블록 묶기·저장 본문·블록 이동·기간 축소 |
| ② | `RouteOptimizerTest`(DP 정확해 = 완전탐색, 고정·시각 제약), `TravelEstimatorTest` | 구간 칩 수단 상속 |
| ③ | — | 디바운스·취소 (가짜 타이머) |
| ④ | `TagoTransitClientTest`(샘플 파싱) | 연결 카드 어긋남 판정 |

검증 명령 : `cd spring-project; .\mvnw test` · `cd frontend; npm test; npm run build`
