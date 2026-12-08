# 여행방 계획안 공동 편집 — 동작(op) 형식 초안

> 상태: **초안 v0.1 (2026-12-02)**. 길 최적화 담당 팀원과 맞춘 뒤 확정한다. 확정 전까지 필드 이름은 바뀔 수 있다.
> 근거: 볼트 `ADR-0010 여행방 실시간은 서버가 순서를 정하는 방식`, `ADR-0011 8단계는 AI 저장 먼저, 공동 편집은 안정 ID와 op 합의 후`, `05_친구 여행방 기획` 5.3절.

## 0. 한눈에

- 방 멤버가 계획안을 고치면 브라우저가 **op 하나**를 REST로 보낸다. 서버가 계획안 단위로 **도착 순서대로 하나씩 적용·저장**하고, 적용된 op를 STOMP로 방 전원에게 보낸다.
- 화면(JS `applyOp`)과 서버(Java)가 **같은 op를 같은 상태에 적용하면 같은 결과**가 나와야 한다. 그래서 이 문서는 상태 모양, op, 적용 후 정리 규칙, 공통 테스트 케이스까지 정한다.
- 모든 위치는 순번이 아니라 **UUID**로 가리킨다. 서버 ID(`item_id`·`region_id`)는 저장할 때마다 바뀌므로 쓰지 않는다.

| 담당 | 내용 |
| --- | --- |
| 팀원 (편집기) | `PlanEditorView` 변경을 `applyOp(state, op)` 한곳으로 모으기, 내 편집 → op 내보내기, 받은 op → 화면 갱신, `plan_items`·`plan_regions`에 UUID 컬럼(14번 스크립트), `PlanService.update`가 UUID 유지 |
| 우리 (여행방) | op API·검증·서버 적용·저장, STOMP 전달, 권한, 충돌 표시, 대기 중 op 재적용 |

## 1. 상태 모양 (op 가 다루는 것)

```jsonc
{
  "proposalId": 12,
  "version": 37,                 // op 하나 적용될 때마다 +1
  "plan": {
    "title": "부산 A안",
    "defaultMode": "TRANSIT",    // CAR | TRANSIT | WALK
    "autoWalk": true,
    "dayStart": "09:00",
    "budget": null,
    "memo": null
  },
  "dayCount": 3,                 // room_proposals.day_count (1~10). 날짜는 방이 정한다
  "dayStarts": ["10:00", null, null], // Day 별 출발 시각 "HH:mm" | null(= plan.dayStart), 길이 = dayCount (16_day_plan.sql)
  "days": [                      // days[0] = Day 1
    [                            // 그날의 지역 블록, 순서대로
      {
        "uid": "8f0c…",          // 블록 UUID (plan_regions.uid)
        "sidoCode": 6, "gugunCode": null,   // 지역 키 규칙은 3절
        "mode": null,            // 블록 이동 수단, null = 계획 기본 상속
        "items": [
          {
            "uid": "1a2b…",      // 장소 UUID (plan_items.uid)
            "attractionNo": 125266,
            "stayMinutes": null, "cost": null, "memo": null,
            "pinned": false, "legMode": null, "legChoice": null,
            "visitTime": null
          }
        ]
      }
    ]
  ],
  "transits": {                  // 도착 블록 uid → 교통편 스냅샷 (PlanTransit 의 저장 필드 그대로, id 류 제외)
    "8f0c…": { "mode": "KTX", "fromName": "서울", "toName": "부산", "depTime": "…", "arrTime": "…", "minutes": 160, "fare": 59800, "inChoice": null, "outChoice": null }
  }
}
```

- 화면 전용 값(`curDay`, `activeUid`, 지도·검색 상태, 장소 이름·사진 같은 표시용 조회 값)은 상태에 넣지 않는다. 장소 표시 정보는 `attractionNo`로 각자 채운다.
- 날짜(`startDate`·`endDate`)와 공개 여부는 op로 바꾸지 않는다. 날짜는 방 여행 날짜와 `dayCount`로 서버가 맞추고, 방 계획안은 항상 비공개다.
- 이동 시간·순서 최적화 결과 같은 **계산 값은 상태에 없다.** 화면이 각자 계산한다(서버는 경로 API를 부르지 않는다).

## 2. 요청·응답·이벤트

```
POST /api/rooms/{roomId}/proposals/{proposalId}/ops
{ "opId": "c7d1…", "baseVersion": 37, "op": { "type": "MOVE_ITEM", … } }

200 { "version": 38, "op": { …서버가 정규화한 op… } }
409 { "code": "TARGET_GONE", "message": "지영님이 방금 지운 장소예요.", "version": 38 }
400 { "code": "INVALID_OP", "message": "…" }
```

- `opId`: 브라우저가 만든 UUID. **같은 `opId`가 다시 오면 처음 결과를 그대로 돌려준다**(재전송 안전).
- `baseVersion`: 보낼 때 알고 있던 버전. 오래돼도 대상 UUID가 살아 있으면 적용한다(거절 사유 아님).
- 새 장소·새 블록의 UUID는 **보내는 쪽 브라우저가 만든다** → 낙관적 반영과 서버 결과의 UUID가 같다.
- 이벤트 `/topic/rooms/{roomId}`: `{ "type": "PROPOSAL_OP", "payload": { "proposalId", "version", "opId", "op" }, "actor": { "userId", "name" }, "at" }`.

## 3. 지역 키 (블록 비교 기준)

`regionKey(sidoCode, gugunCode)` = 시도코드가 **8 이하**(서울~세종)면 `"시도"`, 아니면 `"시도-구군"`. 화면 `utils/plan.js regionKey`·서버 `RegionKey`와 같은 규칙이다. 장소의 지역 키는 관광지의 `areaCode`·`siGunGuCode`로 계산한다.

## 4. op 목록

공통: 모든 op에 `type`. `afterUid: null`은 "맨 앞".

| type | 필드 | 뜻 / 규칙 |
| --- | --- | --- |
| `ADD_ITEM` | `item`(1절 장소 전체, `uid` 포함), `to` | 장소 추가. `to`는 아래 **배치**. 장소는 `attractionNo` **또는** `place`(직접 고른 위치 — `CUSTOM_PLACES_PLAN.md` 2절) 둘 중 하나, 위치면 지역 키를 `place.sidoCode·gugunCode` 로 계산 (17번 스크립트) |
| `MOVE_ITEM` | `uid`, `to` | 장소 옮기기(같은 블록·다른 블록·다른 Day) |
| `REMOVE_ITEM` | `uid` | 장소 삭제 |
| `UPDATE_ITEM` | `uid`, `set` | `set`에 있는 필드만 바꿈: `stayMinutes`(체류 시간, 0~1440)·`cost`·`memo`·`pinned`·`legMode`·`legChoice`·`visitTime`·`placeName`(직접 고른 위치 이름 1~100자 — 관광지 장소면 `INVALID_OP`, 좌표·지역은 못 바꿈). 필드 단위로 나중 도착이 이김 |
| `MOVE_BLOCK` | `blockUid`, `dayNo`, `afterBlockUid` | 블록째 옮기기(같은 Day·다른 Day) |
| `SET_BLOCK_MODE` | `blockUid`, `mode` | 블록 이동 수단(`null` = 상속) |
| `REORDER_BLOCK` | `blockUid`, `order`(장소 uid 배열) | 블록 안 순서를 통째로 바꿈 — **순서 최적화 결과**. `order`가 현재 블록의 장소 uid 집합과 정확히 같아야 함(아니면 `TARGET_GONE`) |
| `SET_TRANSIT` | `toBlockUid`, `transit`(스냅샷 또는 `null`) | 블록 사이 교통편 설정·삭제. 고른 경로(`inChoice`·`outChoice`) 변경도 스냅샷 통째로. `toBlockUid: "RETURN"` = 귀가 교통편(귀가지가 없거나 블록이 없으면 `TARGET_GONE`) |
| `ADD_DAY` | — | 맨 뒤에 빈 Day 추가 (`dayCount` ≤ 10) |
| `REMOVE_DAY` | `dayNo` | 그날 블록·장소·그 블록으로 오는 교통편 삭제, 뒤 Day 당김 (`dayCount` ≥ 1) |
| `SET_DAY_START` | `dayNo`, `start`("HH:mm" 또는 `null`) | Day 출발 시각 (`null` = 계획의 `dayStart`). `ADD_DAY` 는 `null` 을 붙이고 `REMOVE_DAY` 는 그 Day 값을 뺀다 |
| `SET_PLAN` | `set` | `title`·`defaultMode`·`autoWalk`·`dayStart`·`budget`·`memo` 중 있는 것만 |
| `SET_ENDPOINT` | `which`(`ORIGIN`·`RETURN`), `place`, `mode`(RETURN 만 : `SAME`·`PLACE`·`NONE`) | 출발지·귀가지 (18번 스크립트, `CUSTOM_PLACES_PLAN.md` 4-3). 위치 검사는 `ADD_ITEM.place` 와 같고 종류는 `HOME`. 교통편은 건드리지 않는다. **개인 계획 전용** — 여행방 계획안에는 없다 (사람마다 집이 다르고, 남의 집이 보이면 안 된다). 공통 케이스는 `"scope": "plan"` |
| `SET_RETURN_LEG` | `legMode`(`CAR`·`TRANSIT`·`WALK`·`null`), `legChoice`(고른 경로 또는 `null`) | 마지막 장소 → 같은 지역 귀가지 구간 이동 방법 (21번 스크립트). 장소의 `legMode`·`legChoice` 와 같은 뜻(`null` = 자동). **개인 계획 전용**(공통 케이스 34~36 `"scope": "plan"`). 전송 모양에는 정했을 때만 `plan.returnLegMode·returnLegChoice` 로 싣는다 |

**배치 `to`** (`ADD_ITEM`·`MOVE_ITEM`) — 둘 중 하나:

```jsonc
{ "blockUid": "8f0c…", "afterUid": "1a2b…" | null }                 // 기존 블록에 넣기
{ "newBlock": { "uid": "…", "dayNo": 2, "afterBlockUid": "…" | null, "mode": null } }  // 새 블록을 만들어 그 첫 장소로
```

- 기존 블록에 넣을 때 **장소의 지역 키 ≠ 블록 지역 키**면 거절(`INVALID_OP`). 지금 편집기도 다른 지역 블록으로는 옮기지 않는다.
- 새 블록의 지역(`sidoCode`·`gugunCode`)은 op에 쓰지 않고 **장소에서 계산**한다(위조 방지, 양쪽 같은 결과).
- `afterUid`·`afterBlockUid`가 이미 지워졌으면 **거절하지 않고** 그 블록 맨 뒤(블록이면 그 Day 맨 뒤)에 넣는다 — 뜻은 대부분 유지된다.

## 5. 적용 후 정리 (양쪽 필수, 순서대로)

op를 적용한 뒤 매번:

1. **빈 블록 삭제.** 그 블록으로 오는 교통편(`transits[uid]`)도 삭제.
2. **같은 Day 안에서 붙어 있는 같은 지역 키 블록 합치기.** 앞 블록이 남는다(앞 블록의 `uid`·`mode` 유지, 뒤 블록 장소를 뒤에 이어 붙임). 사라진 뒤 블록으로 오던 교통편은 삭제.
3. 장소 `seq`·블록 `seq`는 배열 순서 그대로(저장 때 서버가 다시 매김).
4. **귀가 교통편 정리** : 블록이 하나도 없거나 귀가지가 없으면(`returnMode` NONE, 또는 SAME 인데 출발지 없음) `transits.RETURN` 삭제.

→ 지금 `normalizeDays`와 같은 규칙에 교통편 정리만 더했다. 팀원 편집기의 `normalizeDays`를 이 문서 기준으로 맞추거나, 다르면 알려 주기.

## 6. 거절과 충돌

| 상황 | 결과 |
| --- | --- |
| 대상 `uid`/`blockUid`가 없음 (누가 먼저 지움) | 409 `TARGET_GONE`, 보낸 사람 화면에 "○○님이 방금 지운 장소예요" |
| `REORDER_BLOCK`의 장소 집합이 달라짐 | 409 `TARGET_GONE` ("그 사이 장소가 바뀌었어요") |
| 지역 불일치, 범위 밖 `dayNo`, 장소 100개 초과, `dayCount` 범위 밖, 없는 관광지 | 400 `INVALID_OP` |
| 같은 장소를 두 사람이 동시에 옮김 | 둘 다 적용, 나중 도착이 최종. 진 쪽 화면에 "지영님이 방금 이 장소를 옮겼어요" |
| 방이 확정(`CONFIRMED`)됨, 편집 권한 없음 | 403 |

**브라우저 쪽 흐름 (권장)**: `confirmed`(서버가 확인한 상태)와 `pending`(보냈지만 응답 전인 내 op 목록)을 둔다. 화면 = `confirmed`에 `pending`을 차례로 적용한 결과. 서버 이벤트가 오면 `confirmed`에 적용하고, 내 `opId`면 `pending`에서 뺀 뒤 화면을 다시 계산한다. 내 op가 409면 `pending`에서 빼고 안내. **버전이 건너뛰면**(37 다음에 39) 계획안을 REST로 다시 받는다.

## 7. 서버 적용·저장

- 계획안 단위 직렬화: `room_proposals` 행을 `SELECT … FOR UPDATE` → DB에서 상태 읽기 → op 적용 + 5절 정리 → 저장 → `version + 1` → 커밋 후 이벤트 전송.
- 저장은 지금의 전체 교체 저장(`PlanService.update` 계열)을 쓰되 **UUID를 그대로 다시 넣는다**(팀원 14번 작업이 전제). 장소 100개 이하라 op마다 전체 교체도 감당 가능.
- 서버는 op 적용·저장 중 **경로·교통 API를 부르지 않는다**(카카오·TAGO 쿼터).

## 8. 공통 테스트 케이스

화면·서버 테스트가 **같은 파일**을 읽는다: `spring-project/src/test/resources/room-ops/cases.json` (화면 `frontend/tests/plan-ops.spec.js` 가 읽음). 파일 맨 위 `attractions` 표(관광지 번호 → `areaCode`·`siGunGuCode`)로 장소 지역 키를 계산하고(서버 테스트는 관광지 조회를 이 표로 대신), `error` 가 있으면 `errorAt` 번째 op(없으면 마지막)에서 거절, 그때 `after` 는 거절 직전 상태다. 아래 1~11 + 추가 케이스(합치기 교통편 정리·교통편·Day 추가·범위 밖 Day). 화면 구현은 `frontend/src/utils/planOps.js`. 형식: `{ name, before, ops[], after | error }`. 아래는 최소 묶음(상태는 줄여 씀: 블록 `B(uid, 지역키)[장소 uid…]`).

| # | before | ops | after / error |
| --- | --- | --- | --- |
| 1 | D1: `B(b1,6)[i1,i2]` | `ADD_ITEM i3(부산) to {b1, after i1}` | D1: `B(b1,6)[i1,i3,i2]` |
| 2 | D1: `B(b1,6)[i1]` | `ADD_ITEM i2(경주=35-2) to {newBlock b2, D1, after b1}` | D1: `B(b1,6)[i1]`, `B(b2,35-2)[i2]` |
| 3 | D1: `B(b1,6)[i1]`, `B(b2,35-2)[i2]`, `B(b3,6)[i3]` | `REMOVE_ITEM i2` | D1: `B(b1,6)[i1,i3]` (b2 삭제 → b1·b3 합쳐 b1 남음, `transits[b2]`·`transits[b3]` 삭제) |
| 4 | D1: `B(b1,6)[i1]`; D2: `B(b2,6)[i2]` | `MOVE_ITEM i2 to {b1, after i1}` | D1: `B(b1,6)[i1,i2]`; D2: 비어 있음 |
| 5 | D1: `B(b1,6)[i1]`, `B(b2,35-2)[i2]` | `MOVE_ITEM i1 to {b2, after null}` | error `INVALID_OP` (지역 다름) |
| 6 | D1: `B(b1,6)[i1,i2,i3]` | `REORDER_BLOCK b1 [i3,i1,i2]` | D1: `B(b1,6)[i3,i1,i2]` |
| 7 | D1: `B(b1,6)[i1,i2]` | `REMOVE_ITEM i2` 후 `REORDER_BLOCK b1 [i2,i1]` | 첫 op 적용, 둘째 error `TARGET_GONE` |
| 8 | D1: `B(b1,6)[i1,i2]` | `ADD_ITEM i3 to {b1, after i9(없음)}` | D1: `B(b1,6)[i1,i2,i3]` (없는 기준 → 맨 뒤) |
| 9 | D1: `B(b1,6)[i1]`; D2: `B(b2,35-2)[i2]` | `REMOVE_DAY 1` | `dayCount` -1, D1: `B(b2,35-2)[i2]`, `transits[b1]` 삭제 |
| 10 | D1: `B(b1,6)[i1]`, `B(b2,35-2)[i2]` | `MOVE_BLOCK b2 D1 after null` | D1: `B(b2,35-2)[i2]`, `B(b1,6)[i1]` |
| 11 | i1 `stayMinutes=60, memo="a"` | `UPDATE_ITEM i1 {stayMinutes:90}` | i1 `stayMinutes=90, memo="a"` |
| 12 | 같은 `opId`로 `ADD_ITEM` 두 번 | — | 한 번만 적용, 둘째 응답은 첫 결과와 같음 (서버 전용) |

## 9. 팀원에게 확인할 것

1. UUID 컬럼 이름·형식: `plan_items.uid`, `plan_regions.uid` `CHAR(36)` 제안. 상세 조회 응답에도 `uid`를 실어 줄 수 있는지.
2. 편집기 `normalizeDays`가 5절 규칙(앞 블록 uid·mode 유지, 빈 블록·합쳐진 블록의 교통편 삭제)과 같은지.
3. `utils/plan.js`의 `moveItem`·`moveBlock`·`resizeDays`를 `applyOp`가 그대로 써도 되는지(지금은 인덱스 기반 → uid 기반으로 바꿔야 함).
4. 순서 최적화 결과를 `REORDER_BLOCK` 하나로 내보내는 것, 교통편 고르기를 `SET_TRANSIT` 스냅샷 통째로 보내는 것에 동의하는지.
5. 공통 테스트 파일 위치와, 프론트 테스트가 그 파일을 읽는 방식.
6. 숙소 자동 📌(`contentTypeId 32`)처럼 **추가할 때 정해지는 기본값**은 보내는 쪽이 `item`에 채워 보낸다(받는 쪽이 다시 계산하지 않음) — 동의 여부.
