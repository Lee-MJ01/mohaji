import { MAX_DAYS, MAX_ITEMS, RETURN, RETURN_MODES, blockKey, newBlock, placeKey, returnPlace } from './plan';

/**
 * 계획 편집 동작(op) 적용 — docs/ROOM_PLAN_OPS.md (여행방 계획안 공동 편집) 와 같은 규칙.
 * 화면(이 파일)과 서버(Java)가 같은 op 를 같은 상태에 적용하면 같은 결과가 나와야 한다.
 * 공통 테스트 : spring-project/src/test/resources/room-ops/cases.json
 *
 * 상태(doc) 는 편집기 상태와 같은 모양이다 :
 *   { title, defaultMode, autoWalk, dayStart, budget, memo,   // 계획 값 (SET_PLAN)
 *     dayStarts: [ Day 별 출발 "HH:mm" | null ],                // SET_DAY_START (null = dayStart)
 *     days: [ [ { uid, sidoCode, gugunCode, name, mode, items: [ { uid, attractionNo | place, ...저장 필드, ...표시 필드 } ] } ] ],
 *     transits: { 도착 블록 uid → 교통편 스냅샷, RETURN → 귀가 교통편 },
 *     origin: 출발지 위치|null, returnMode: 'SAME'|'PLACE'|'NONE', returnTo: 귀가지 위치|null,   // SET_ENDPOINT
 *     returnLegMode: 'CAR'|'TRANSIT'|'WALK'|null, returnLegChoice: 고른 경로|null }               // SET_RETURN_LEG
 * 문서의 전송 모양({ plan: {...}, dayCount, days, transits }) 과는 toWire / fromWire 로 바꾼다.
 *
 * applyOp 는 원본을 바꾸지 않고 새 상태를 돌려주며(블록·장소 배열을 새로 만든다), 적용 뒤 5절 정리를 한다.
 * 거절은 OpError(code = 'TARGET_GONE' | 'INVALID_OP') 를 던진다.
 */

export class OpError extends Error {
  constructor(code, message) {
    super(message);
    this.code = code;
  }
}

/** UPDATE_ITEM 으로 바꿀 수 있는 장소 필드 · SET_PLAN 으로 바꿀 수 있는 계획 값 */
export const ITEM_FIELDS = ['stayMinutes', 'cost', 'memo', 'pinned', 'legMode', 'legChoice', 'visitTime'];
/** 직접 고른 위치 종류 (출발지·귀가지 HOME 은 장소로 못 넣는다) */
const PLACE_KINDS = ['PLACE', 'HOTEL'];
export const PLAN_FIELDS = ['title', 'defaultMode', 'autoWalk', 'dayStart', 'budget', 'memo'];
/** SET_ENDPOINT 로 바꾸는 계획 값 (전송 모양에서는 plan 안에 함께 싣는다) */
export const ENDPOINT_FIELDS = ['origin', 'returnMode', 'returnTo', 'returnLegMode', 'returnLegChoice'];
const MODES = ['CAR', 'TRANSIT', 'WALK'];
const HHMM = /^([01]\d|2[0-3]):[0-5]\d$/;

const gone = (what) => new OpError('TARGET_GONE', what);
const invalid = (what) => new OpError('INVALID_OP', what);

/** 블록·장소 배열만 새로 (장소 객체는 그대로 공유 — 바꿀 장소만 새 객체로 만든다) */
function clone(doc) {
  return {
    ...doc,
    days: doc.days.map((bs) => bs.map((b) => ({ ...b, items: b.items.slice() }))),
    transits: { ...(doc.transits || {}) },
    dayStarts: doc.days.map((_, d) => doc.dayStarts?.[d] || null),
  };
}

function findItem(doc, uid) {
  for (let d = 0; d < doc.days.length; d++) {
    for (let b = 0; b < doc.days[d].length; b++) {
      const i = doc.days[d][b].items.findIndex((it) => it.uid === uid);
      if (i >= 0) return { d, b, i };
    }
  }
  return null;
}
function findBlock(doc, uid) {
  for (let d = 0; d < doc.days.length; d++) {
    const b = doc.days[d].findIndex((x) => x.uid === uid);
    if (b >= 0) return { d, b };
  }
  return null;
}
const itemCount = (doc) => doc.days.reduce((a, bs) => a + bs.reduce((x, b) => x + b.items.length, 0), 0);

/** afterUid 다음 위치 (null = 맨 앞, 없는 uid = 맨 뒤 — "거절하지 않고 맨 뒤") */
function indexAfter(list, afterUid) {
  if (afterUid == null) return 0;
  const i = list.findIndex((x) => x.uid === afterUid);
  return i < 0 ? list.length : i + 1;
}

/**
 * 장소는 관광지(attractionNo) 또는 직접 고른 위치(place) 둘 중 하나 — 서버 PlanServiceImpl.checkPlace 와 같은 규칙
 * (지역 코드가 실제 있는지는 서버만 본다)
 */
function checkPlace(it) {
  if (!it?.uid || (it.attractionNo == null) === (it.place == null)) throw invalid('장소 정보를 확인해 주세요.');
  if (it.place) checkLocation(it.place, PLACE_KINDS);
}
/** 위치 값 검사 : 이름 1~100자 · 국내 좌표 · 시도 코드 · 종류 (kinds 중 하나 또는 없음) */
function checkLocation(p, kinds) {
  const name = typeof p.name === 'string' ? p.name.trim() : '';
  if (!name || name.length > 100) throw invalid('위치 이름은 1~100자예요.');
  const inKorea = Number.isFinite(p.lat) && Number.isFinite(p.lng) && p.lat >= 32 && p.lat <= 39.5 && p.lng >= 124 && p.lng <= 132;
  if (!inKorea) throw invalid('위치 좌표를 확인해 주세요.');
  if (!Number.isInteger(p.sidoCode)) throw invalid('위치의 지역을 확인해 주세요.');
  if (p.kind != null && !kinds.includes(p.kind)) throw invalid('위치 종류를 확인해 주세요.');
}

const dayOk = (doc, dayNo) => Number.isInteger(dayNo) && dayNo >= 1 && dayNo <= doc.days.length;

/** 배치 to : { blockUid, afterUid } 기존 블록 · { newBlock: { uid, dayNo, afterBlockUid, mode } } 새 블록 */
function place(doc, item, to) {
  if (!to) throw invalid('배치(to)가 없어요.');
  if (to.newBlock) {
    const nb = to.newBlock;
    if (!nb.uid || findBlock(doc, nb.uid)) throw invalid('새 블록 uid 를 확인해 주세요.');
    if (!dayOk(doc, nb.dayNo)) throw invalid('없는 Day 예요.');
    if (nb.mode != null && !MODES.includes(nb.mode)) throw invalid('이동 수단을 확인해 주세요.');
    // 새 블록의 지역은 op 에 쓰지 않고 장소에서 계산한다 (양쪽 같은 결과)
    const blk = { ...newBlock(item, { mode: nb.mode ?? null }), uid: nb.uid, items: [item] };
    const day = doc.days[nb.dayNo - 1];
    day.splice(indexAfter(day, nb.afterBlockUid), 0, blk);
    return;
  }
  const loc = findBlock(doc, to.blockUid);
  if (!loc) throw gone('그 사이 지역 블록이 사라졌어요.');
  const blk = doc.days[loc.d][loc.b];
  if (blockKey(blk) !== placeKey(item)) throw invalid('다른 지역 블록에는 넣을 수 없어요.');
  blk.items.splice(indexAfter(blk.items, to.afterUid), 0, item);
}

/** 5절 정리 : 빈 블록 삭제(교통편도), 같은 Day 에 붙은 같은 지역 블록 합치기(앞 블록 uid·mode 유지, 뒤 블록 교통편 삭제) */
export function normalizeDoc(doc) {
  const transits = { ...(doc.transits || {}) };
  const days = doc.days.map((bs) => {
    const out = [];
    bs.forEach((b) => {
      if (!b.items.length) { delete transits[b.uid]; return; }
      const prev = out[out.length - 1];
      if (prev && blockKey(prev) === blockKey(b)) {
        prev.items = [...prev.items, ...b.items];
        delete transits[b.uid];
      } else {
        out.push({ ...b, items: b.items.slice() });
      }
    });
    return out;
  });
  // 남아 있지 않은 블록으로 가는 교통편도 지운다 (귀가 교통편은 블록이 있고 귀가지가 있을 때만 남는다)
  const alive = new Set(days.flat().map((b) => b.uid));
  if (alive.size && returnPlace(doc)) alive.add(RETURN);
  Object.keys(transits).forEach((k) => { if (!alive.has(k)) delete transits[k]; });
  return { ...doc, days, transits };
}

/**
 * op 하나 적용 → 새 상태. ctx.maxDays(기본 30, 여행방 10) · ctx.maxItems(기본 100)
 */
export function applyOp(doc, op, ctx = {}) {
  const maxDays = ctx.maxDays ?? MAX_DAYS;
  const maxItems = ctx.maxItems ?? MAX_ITEMS;
  if (!op || !op.type) throw invalid('op 형식을 확인해 주세요.');
  const s = clone(doc);
  switch (op.type) {
    case 'ADD_ITEM': {
      const it = op.item;
      checkPlace(it);
      if (findItem(s, it.uid)) throw invalid('이미 있는 장소 uid 예요.');
      if (itemCount(s) >= maxItems) throw invalid(`장소는 ${maxItems}개까지 담을 수 있어요.`);
      place(s, { ...it }, op.to);
      break;
    }
    case 'MOVE_ITEM': {
      const loc = findItem(s, op.uid);
      if (!loc) throw gone('그 사이 지워진 장소예요.');
      const [it] = s.days[loc.d][loc.b].items.splice(loc.i, 1);
      place(s, it, op.to);
      break;
    }
    case 'REMOVE_ITEM': {
      const loc = findItem(s, op.uid);
      if (!loc) throw gone('그 사이 지워진 장소예요.');
      s.days[loc.d][loc.b].items.splice(loc.i, 1);
      break;
    }
    case 'UPDATE_ITEM': {
      const loc = findItem(s, op.uid);
      if (!loc) throw gone('그 사이 지워진 장소예요.');
      const set = op.set || {};
      if (set.legMode != null && !MODES.includes(set.legMode)) throw invalid('이동 수단을 확인해 주세요.');
      if (set.stayMinutes != null && !(Number.isInteger(set.stayMinutes) && set.stayMinutes >= 0 && set.stayMinutes <= 1440)) {
        throw invalid('체류 시간은 0~24시간이에요.');
      }
      const items = s.days[loc.d][loc.b].items;
      const next = { ...items[loc.i] };
      ITEM_FIELDS.forEach((f) => { if (Object.prototype.hasOwnProperty.call(set, f)) next[f] = set[f]; });
      // 직접 고른 위치 이름 고치기 (좌표·지역은 못 바꾼다 — 블록 지역이 바뀌지 않게)
      if (Object.prototype.hasOwnProperty.call(set, 'placeName')) {
        const name = typeof set.placeName === 'string' ? set.placeName.trim() : '';
        if (!next.place) throw invalid('직접 고른 위치만 이름을 바꿀 수 있어요.');
        if (!name || name.length > 100) throw invalid('위치 이름은 1~100자예요.');
        next.place = { ...next.place, name };
        if ('title' in next) next.title = name; // 화면 표시 값도 같이 (전송 상태에는 없다)
      }
      items[loc.i] = next;
      break;
    }
    case 'MOVE_BLOCK': {
      const loc = findBlock(s, op.blockUid);
      if (!loc) throw gone('그 사이 지역 블록이 사라졌어요.');
      if (!dayOk(s, op.dayNo)) throw invalid('없는 Day 예요.');
      const [blk] = s.days[loc.d].splice(loc.b, 1);
      const day = s.days[op.dayNo - 1];
      day.splice(indexAfter(day, op.afterBlockUid), 0, blk);
      break;
    }
    case 'SET_BLOCK_MODE': {
      const loc = findBlock(s, op.blockUid);
      if (!loc) throw gone('그 사이 지역 블록이 사라졌어요.');
      if (op.mode != null && !MODES.includes(op.mode)) throw invalid('이동 수단을 확인해 주세요.');
      s.days[loc.d][loc.b] = { ...s.days[loc.d][loc.b], mode: op.mode ?? null };
      break;
    }
    case 'REORDER_BLOCK': {
      const loc = findBlock(s, op.blockUid);
      if (!loc) throw gone('그 사이 지역 블록이 사라졌어요.');
      const blk = s.days[loc.d][loc.b];
      const order = op.order || [];
      const byUid = new Map(blk.items.map((it) => [it.uid, it]));
      if (order.length !== byUid.size || new Set(order).size !== order.length || !order.every((u) => byUid.has(u))) {
        throw gone('그 사이 장소가 바뀌었어요.');
      }
      blk.items = order.map((u) => byUid.get(u));
      break;
    }
    case 'SET_TRANSIT': {
      if (op.toBlockUid === RETURN) {
        if (!returnPlace(s) || !s.days.some((bs) => bs.length)) throw gone('그 사이 귀가지가 사라졌어요.');
      } else if (!findBlock(s, op.toBlockUid)) throw gone('그 사이 지역 블록이 사라졌어요.');
      if (op.transit) s.transits[op.toBlockUid] = { ...op.transit };
      else delete s.transits[op.toBlockUid];
      break;
    }
    case 'SET_ENDPOINT': {
      // 출발지 : { which: 'ORIGIN', place|null } · 귀가 : { which: 'RETURN', mode, place(mode PLACE 일 때) }
      // 교통편은 그대로 둔다 (지역이 바뀌면 연결 카드가 "다시 선택 필요" 로 알린다)
      const home = (p) => { checkLocation(p, ['HOME']); return { ...p, name: p.name.trim(), kind: 'HOME' }; };
      if (op.which === 'ORIGIN') {
        s.origin = op.place ? home(op.place) : null;
      } else if (op.which === 'RETURN') {
        if (!Object.prototype.hasOwnProperty.call(RETURN_MODES, op.mode)) throw invalid('귀가 방식을 확인해 주세요.');
        if (op.mode === 'PLACE' && !op.place) throw invalid('귀가지를 골라 주세요.');
        s.returnMode = op.mode;
        s.returnTo = op.mode === 'PLACE' ? home(op.place) : null;
      } else {
        throw invalid('출발지·귀가지 중 무엇인지 확인해 주세요.');
      }
      break;
    }
    case 'SET_RETURN_LEG': {
      // 마지막 장소 → 귀가지(같은 지역) 구간 이동 방법 (21_return_leg.sql) — 개인 계획 전용, 장소의 legMode·legChoice 와 같은 뜻
      if (op.legMode != null && !MODES.includes(op.legMode)) throw invalid('이동 수단을 확인해 주세요.');
      s.returnLegMode = op.legMode ?? null;
      s.returnLegChoice = op.legChoice ?? null;
      break;
    }
    case 'ADD_DAY': {
      if (s.days.length >= maxDays) throw invalid(`여행은 ${maxDays}일까지예요.`);
      s.days.push([]);
      s.dayStarts.push(null);
      break;
    }
    case 'REMOVE_DAY': {
      if (!dayOk(s, op.dayNo)) throw invalid('없는 Day 예요.');
      if (s.days.length <= 1) throw invalid('Day 는 하나 이상 있어야 해요.');
      s.days[op.dayNo - 1].forEach((b) => delete s.transits[b.uid]);
      s.days.splice(op.dayNo - 1, 1);
      s.dayStarts.splice(op.dayNo - 1, 1);
      break;
    }
    case 'SET_DAY_START': {
      if (!dayOk(s, op.dayNo)) throw invalid('없는 Day 예요.');
      if (op.start != null && !HHMM.test(op.start)) throw invalid('출발 시각을 확인해 주세요 (HH:mm).');
      s.dayStarts[op.dayNo - 1] = op.start || null;
      break;
    }
    case 'SET_PLAN': {
      const set = op.set || {};
      if (set.defaultMode != null && !MODES.includes(set.defaultMode)) throw invalid('이동 수단을 확인해 주세요.');
      PLAN_FIELDS.forEach((f) => { if (Object.prototype.hasOwnProperty.call(set, f)) s[f] = set[f]; });
      break;
    }
    default:
      throw invalid(`모르는 op 예요 (${op.type}).`);
  }
  return normalizeDoc(s);
}

// ------------------------------------------------------------------ 전송 모양 (ROOM_PLAN_OPS.md 1절)

/** 편집기 상태 → 문서의 상태 모양 { plan, dayCount, days, transits } (표시용 필드는 그대로 실림) */
export function toWire(doc) {
  const plan = {};
  PLAN_FIELDS.forEach((f) => { plan[f] = doc[f] ?? null; });
  // 출발지·귀가지는 정했을 때만 싣는다 (없음 + 출발지로 = 기본값)
  if (doc.origin || doc.returnTo || (doc.returnMode && doc.returnMode !== 'SAME')) {
    ['origin', 'returnMode', 'returnTo'].forEach((f) => { plan[f] = doc[f] ?? (f === 'returnMode' ? 'SAME' : null); });
    // 귀가 구간 이동 방법은 정했을 때만 (21_return_leg.sql — 여행방 계획안에는 없다)
    ['returnLegMode', 'returnLegChoice'].forEach((f) => { if (doc[f]) plan[f] = doc[f]; });
  }
  return { plan, dayCount: doc.days.length, dayStarts: doc.days.map((_, d) => doc.dayStarts?.[d] || null), days: doc.days, transits: doc.transits || {} };
}

/** 문서의 상태 모양 → 편집기 상태 조각 (블록 이름은 장소에서 다시 계산할 수 있도록 그대로 둔다) */
export function fromWire(wire) {
  const days = (wire.days || []).map((bs) => bs.map((b) => ({ name: b.name ?? '', mode: null, ...b, items: (b.items || []).slice() })));
  while (days.length < (wire.dayCount || 0)) days.push([]);
  return { ...(wire.plan || {}), dayStarts: days.map((_, d) => wire.dayStarts?.[d] || null), days, transits: { ...(wire.transits || {}) } };
}
