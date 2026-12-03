import { haversineKm } from './geo';

export const DAY_MS = 86400000;
export const MAX_DAYS = 30;
export const MAX_ITEMS = 100;
export const MAX_REGIONS = 60;
export const WEEK = ['일', '월', '화', '수', '목', '금', '토'];

/** 이동 수단 (서버 TravelMode 와 같은 값) */
export const MODES = [
  { id: 'TRANSIT', em: '🚇', name: '대중교통' },
  { id: 'CAR', em: '🚗', name: '자동차' },
  { id: 'WALK', em: '🚶', name: '도보' },
];
export const modeOf = (id) => MODES.find((m) => m.id === id) || MODES[0];

export const toDate = (s) => new Date(String(s).slice(0, 10) + 'T00:00:00');
export const iso = (d) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
export const addDays = (s, n) => iso(new Date(toDate(s).getTime() + n * DAY_MS));
/** 시작일~종료일의 일수 (양 끝 포함) */
export const daysBetween = (start, end) => Math.round((toDate(end) - toDate(start)) / DAY_MS) + 1;

// ---------------------------------------------------------------- 지역 블록

/** 시 단위로 묶는 시도코드 상한 (1 서울 ~ 8 세종). 서버 RegionKey 와 같은 규칙 */
const CITY_MAX_CODE = 8;

/** 지역 키 : 특별·광역시·세종은 "시도", 도는 "시도-구군" */
export function regionKey(areaCode, siGunGuCode) {
  const sido = Number(areaCode) || 0;
  return sido <= CITY_MAX_CODE ? String(sido) : `${sido}-${siGunGuCode ?? ''}`;
}
/** 장소(관광지)의 지역 키 · 이름 */
export const placeKey = (p) => regionKey(p.areaCode, p.siGunGuCode);
export function placeRegionName(p) {
  const n = (Number(p.areaCode) || 0) <= CITY_MAX_CODE ? p.sidoName : p.gugunName || p.sidoName;
  return n || '지역 미상';
}
export const blockKey = (b) => regionKey(b.sidoCode, b.gugunCode);

/**
 * 안정 ID (UUID) : 블록·장소를 저장해도 바뀌지 않는 이름 — 서버 plan_regions.uid·plan_items.uid (14_plan_uid.sql),
 * 공동 편집 op 가 이 값으로 위치를 가리킨다 (docs/ROOM_PLAN_OPS.md). 서버가 준 uid 가 있으면 그대로 쓴다
 */
export function newUid() {
  if (globalThis.crypto?.randomUUID) return globalThis.crypto.randomUUID();
  // crypto.randomUUID 가 없는 환경(오래된 브라우저·http 원격 주소)용 v4 형식
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (c) => {
    const r = Math.floor(Math.random() * 16);
    return (c === 'x' ? r : (r & 0x3) | 0x8).toString(16);
  });
}
/** 새 지역 블록 uid (저장해 둔 계획을 되살릴 때도 쓴다) */
export const nextBlockUid = () => newUid();
/** 장소 하나로 새 블록 (지역 코드·이름은 장소에서) */
export function newBlock(place, extra = {}) {
  const city = (Number(place.areaCode) || 0) <= CITY_MAX_CODE;
  return {
    uid: newUid(), sidoCode: Number(place.areaCode) || 0, gugunCode: city ? null : place.siGunGuCode ?? null,
    name: placeRegionName(place), mode: null, items: [], ...extra,
  };
}

/** Day 의 블록들에 담긴 장소를 순서대로 */
export const dayItems = (blocks) => blocks.flatMap((b) => b.items);
export const allItemsOf = (days) => days.flatMap(dayItems);

/** 빈 블록을 없애고, 같은 Day 안에서 붙어 있는 같은 지역 블록은 하나로 합친다 (원본 유지) */
export function normalizeDays(days) {
  return days.map((blocks) => {
    const out = [];
    blocks.forEach((b) => {
      if (!b.items.length) return;
      const prev = out[out.length - 1];
      if (prev && blockKey(prev) === blockKey(b)) prev.items = [...prev.items, ...b.items];
      else out.push({ ...b, items: b.items.slice() });
    });
    return out;
  });
}

/** 서버 응답(regions + items.regionIdx) → Day 별 블록 배열 */
export function daysFromDetail(regions, items, n, mapItem = (it) => it) {
  const days = Array.from({ length: n }, () => []);
  const blocks = regions.map((r) => ({
    uid: r.uid || newUid(), sidoCode: r.sidoCode, gugunCode: r.gugunCode ?? null, name: r.name, mode: r.mode ?? null, items: [],
  }));
  regions.forEach((r, i) => days[r.dayNo - 1]?.push(blocks[i]));
  items.forEach((it) => blocks[it.regionIdx]?.items.push(mapItem(it)));
  return days;
}

/**
 * 블록 d 가 앞 블록과 이어지는지 : 같은 Day 의 앞 블록, 또는 (Day 첫 블록이면) 앞 Day 들 중 마지막 블록과 비교.
 * 반환 { prev: 앞 블록|null, same: 같은 지역인지 } — prev 가 없으면 여행의 첫 지역
 */
export function prevBlock(days, d, b) {
  if (b > 0) return { prev: days[d][b - 1], same: blockKey(days[d][b - 1]) === blockKey(days[d][b]) };
  for (let i = d - 1; i >= 0; i--) {
    const last = days[i][days[i].length - 1];
    if (last) return { prev: last, same: blockKey(last) === blockKey(days[d][b]) };
  }
  return { prev: null, same: false };
}

/** 한 날의 장소들 사이 직선거리 합(km) */
export function dayKm(items) {
  let km = 0;
  for (let i = 1; i < items.length; i++) {
    const a = items[i - 1]; const b = items[i];
    if (a.latitude && b.latitude) km += haversineKm([a.latitude, a.longitude], [b.latitude, b.longitude]);
  }
  return km;
}

export const spentTotal = (days) => allItemsOf(days).reduce((a, it) => a + (Number(it.cost) || 0), 0);

/**
 * 장소 드래그 결과 반영 (같은 블록 안·블록 사이·Day 사이). 지역이 다른 블록으로는 옮기지 않는다.
 * 원본을 바꾸지 않고 새 배열을 돌려준다 (빈 블록 정리·이웃 같은 지역 합치기 포함).
 */
export function moveItem(days, { fromDay, fromBlock, toDay, toBlock, oldIndex, newIndex }) {
  const src = days[fromDay]?.[fromBlock]; const dst = days[toDay]?.[toBlock];
  if (!src || !dst || blockKey(src) !== blockKey(dst)) return days;
  const next = days.map((bs) => bs.map((b) => ({ ...b, items: b.items.slice() })));
  const [it] = next[fromDay][fromBlock].items.splice(oldIndex, 1);
  if (!it) return days;
  next[toDay][toBlock].items.splice(newIndex, 0, it);
  return normalizeDays(next);
}

/** 블록째 드래그 (같은 Day 안·Day 사이) */
export function moveBlock(days, { fromDay, toDay, oldIndex, newIndex }) {
  const next = days.map((bs) => bs.slice());
  const [b] = next[fromDay].splice(oldIndex, 1);
  if (!b) return days;
  next[toDay].splice(newIndex, 0, b);
  return normalizeDays(next);
}

/** 기간이 줄면 잘려 나간 날의 블록을 마지막 날 뒤에 붙인다. moved 는 옮겨진 장소 수 */
export function resizeDays(days, n) {
  const next = days.map((bs) => bs.slice());
  if (n > next.length) {
    while (next.length < n) next.push([]);
    return { days: next, moved: 0 };
  }
  if (n < next.length) {
    const cut = next.splice(n).flat();
    next[n - 1].push(...cut);
    return { days: normalizeDays(next), moved: dayItems(cut).length };
  }
  return { days: next, moved: 0 };
}

/** 저장 요청 본문 : regions(Day·순서대로) + items(regionIdx) + transits(toRegionIdx, 연결 카드가 있는 블록만) */
export function buildPlanBody(s) {
  const regions = [];
  const items = [];
  const transits = [];
  s.days.forEach((blocks, di) => blocks.forEach((b, bi) => {
    const idx = regions.length;
    const t = s.transits?.[b.uid];
    const link = prevBlock(s.days, di, bi);
    if (t && link.prev && !link.same) {
      const { toRegionIdx: _drop, ...rest } = t;
      const json = (v) => (v ? (typeof v === 'string' ? v : JSON.stringify(v)) : null);
      transits.push({ ...rest, inChoice: json(t.inChoice), outChoice: json(t.outChoice), toRegionIdx: idx });
    }
    regions.push({ uid: b.uid, dayNo: di + 1, sidoCode: b.sidoCode, gugunCode: b.gugunCode ?? null, mode: b.mode || null });
    b.items.forEach((it) => items.push({
      uid: it.uid, dayNo: di + 1, regionIdx: idx, attractionNo: it.attractionNo,
      visitTime: it.visitTime || null, stayMinutes: it.stayMinutes ?? null, cost: it.cost ?? null, memo: it.memo || null,
      pinned: !!it.pinned, legMode: it.legMode || null,
      legChoice: it.legChoice ? (typeof it.legChoice === 'string' ? it.legChoice : JSON.stringify(it.legChoice)) : null,
    }));
  }));
  return {
    title: s.title.trim(), startDate: s.startDate, endDate: s.endDate,
    budget: s.budget || null, memo: s.memo || null, isPublic: s.isPublic,
    defaultMode: s.defaultMode || 'TRANSIT', autoWalk: s.autoWalk !== false, dayStart: s.dayStart || '09:00',
    dayStarts: s.days.map((_, d) => s.dayStarts?.[d] || null),
    regions, items, transits,
  };
}

/** Day 수가 바뀔 때 Day 별 출발 시각 목록 길이를 맞춘다 (null = 계획의 하루 시작) */
export const fitDayStarts = (list, n) => Array.from({ length: n }, (_, d) => list?.[d] || null);
