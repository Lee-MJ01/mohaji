import { MAX_DAYS, addDays, daysBetween, nextBlockUid } from '@/utils/plan';

/** 로그인 전에 만든 새 계획을 이 기기에 잠깐 보관한다 (저장할 때 로그인하고 이어서 저장) */
export const GUEST_KEY = 'enjoytrip.guestPlan';
export const GUIDE_KEY = 'enjoytrip.planGuideSeen';
const VERSION = 1;
const FIELDS = ['title', 'startDate', 'endDate', 'budget', 'memo', 'isPublic', 'defaultMode', 'autoWalk', 'dayStart', 'dayStarts'];
const DATE_RE = /^\d{4}-\d{2}-\d{2}$/;

const read = (k) => { try { return localStorage.getItem(k); } catch { return null; } };
const write = (k, v) => { try { localStorage.setItem(k, v); return true; } catch { return false; } };
const remove = (k) => { try { localStorage.removeItem(k); } catch { /* 무시 */ } };

/** 편집 상태 → 평범한 JSON 스냅샷 (uid·반응형 프록시 제거) */
export function makeSnapshot(state) {
  const snap = { v: VERSION, curDay: state.curDay || 0 };
  FIELDS.forEach((f) => { snap[f] = Array.isArray(state[f]) ? [...state[f]] : state[f]; });
  snap.days = JSON.parse(JSON.stringify(state.days || []));
  snap.transits = JSON.parse(JSON.stringify(state.transits || {}));
  return snap;
}

export function writeSnapshot(state) {
  try { return write(GUEST_KEY, JSON.stringify(makeSnapshot(state))); } catch { return false; }
}

/** 저장된 스냅샷 (없거나 깨졌으면 null) */
export function readSnapshot() {
  const raw = read(GUEST_KEY);
  if (!raw) return null;
  try {
    const s = JSON.parse(raw);
    if (!s || s.v !== VERSION || !Array.isArray(s.days) || !DATE_RE.test(s.startDate) || !DATE_RE.test(s.endDate)) return null;
    return s;
  } catch {
    return null;
  }
}

export const clearSnapshot = () => remove(GUEST_KEY);

/** 스냅샷에 담을 만한 내용이 있나 (장소가 하나라도 있으면) */
export const hasContent = (snap) => !!snap && snap.days.some((bs) => bs.some((b) => b.items?.length));

/**
 * 스냅샷 → 화면 상태 조각. 지역 블록 uid 는 새로 매기고(새 블록과 겹치지 않게) 교통편 키도 같이 바꾼다.
 * 장소 uid 는 화면에서 붙인다 (withItem)
 */
export function restoreSnapshot(snap, withItem = (it) => it) {
  const map = {};
  const days = snap.days.map((bs) => bs.map((b) => {
    const uid = nextBlockUid();
    map[b.uid] = uid;
    return { ...b, uid, items: (b.items || []).map(withItem) };
  }));
  const transits = {};
  Object.entries(snap.transits || {}).forEach(([k, t]) => { if (map[k]) transits[map[k]] = t; });
  const out = { days, transits, curDay: Math.min(Math.max(0, snap.curDay || 0), Math.max(0, days.length - 1)) };
  FIELDS.forEach((f) => { if (snap[f] !== undefined) out[f] = snap[f]; });
  return out;
}

const validDate = (s) => typeof s === 'string' && DATE_RE.test(s) && addDays(s, 0) === s; // 2026-02-31 같은 날짜는 걸러낸다

/**
 * 주소의 ?start=&end=&sido= 미리 채우기. 날짜가 올바르지 않으면 날짜는 무시한다.
 * 반환 { startDate, endDate, sido } (없는 값은 null)
 */
export function parsePrefill(query = {}) {
  const out = { startDate: null, endDate: null, sido: null };
  const start = [].concat(query.start)[0];
  const end = [].concat(query.end)[0];
  if (validDate(start)) {
    let e = validDate(end) && end >= start ? end : addDays(start, 1);
    if (daysBetween(start, e) > MAX_DAYS) e = addDays(start, MAX_DAYS - 1);
    out.startDate = start;
    out.endDate = e;
  }
  const sido = Number([].concat(query.sido)[0]);
  if (Number.isInteger(sido) && sido > 0) out.sido = sido;
  return out;
}

// ---------------- 처음 오는 사람 안내 ----------------
export const guideSeen = () => read(GUIDE_KEY) === '1';
export const markGuideSeen = () => { write(GUIDE_KEY, '1'); };
