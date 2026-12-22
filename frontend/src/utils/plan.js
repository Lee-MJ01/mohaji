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
/**
 * 장소의 지역 코드 { areaCode, siGunGuCode } : 직접 고른 위치(place)면 그 코드가 우선 (op 로 받은 장소도 같은 결과),
 * 관광지면 조회해 둔 areaCode·siGunGuCode
 */
export function placeArea(p) {
  if (p?.place) return { areaCode: p.place.sidoCode, siGunGuCode: p.place.gugunCode ?? null };
  return { areaCode: p.areaCode, siGunGuCode: p.siGunGuCode };
}
/** 장소(관광지·직접 고른 위치)의 지역 키 · 이름 */
export const placeKey = (p) => { const a = placeArea(p); return regionKey(a.areaCode, a.siGunGuCode); };
export function placeRegionName(p) {
  const n = (Number(placeArea(p).areaCode) || 0) <= CITY_MAX_CODE ? p.sidoName : p.gugunName || p.sidoName;
  return n || '지역 미상';
}

// ---------------------------------------------------------------- 직접 고른 위치 (docs/CUSTOM_PLACES_PLAN.md)

export const PLACE_KINDS = { PLACE: { em: '📍', name: '장소' }, HOTEL: { em: '🏨', name: '숙소' } };
/** 관광지 숙박 유형 — 직접 고른 숙소도 같게 (다음 날 출발 기준·자동 📌) */
export const HOTEL_TYPE = 32;
export const isCustom = (it) => !!it?.place;
/** 카카오맵 장소 링크 (지도에서 찍은 곳은 null) */
export const kakaoPlaceUrl = (it) => (it?.place?.kakaoId ? `https://place.map.kakao.com/${encodeURIComponent(it.place.kakaoId)}` : null);

/**
 * /api/places 결과(PlaceResult) → 계획 장소. kind 를 주면 그걸로(사용자가 숙소로 담기 등), 아니면 결과의 추천값.
 * place 는 서버 저장 모양 그대로, 나머지는 관광지 장소와 같은 표시 값
 */
export function itemFromPlace(r, kind = r.kind) {
  const k = kind === 'HOTEL' ? 'HOTEL' : 'PLACE';
  const place = {
    name: String(r.name || '').trim().slice(0, 100), addr: r.addr || null, lat: r.lat, lng: r.lng,
    sidoCode: r.sidoCode, gugunCode: r.gugunCode ?? null, kind: k, kakaoId: r.kakaoId || null,
  };
  return {
    attractionNo: null, place, title: place.name, firstImage1: null, latitude: r.lat, longitude: r.lng,
    contentTypeId: k === 'HOTEL' ? HOTEL_TYPE : null, areaCode: r.sidoCode, siGunGuCode: r.gugunCode ?? null,
    sidoName: r.sidoName || '', gugunName: r.gugunName || '',
    visitTime: null, stayMinutes: null, cost: null, memo: null, pinned: k === 'HOTEL', legMode: null,
  };
}
/** 같은 Day 에 이미 담긴 같은 곳인지 (카카오 ID, 없으면 이름 + 좌표 약 10m) */
export function samePlace(a, b) {
  if (!a?.place || !b?.place) return false;
  if (a.place.kakaoId && b.place.kakaoId) return a.place.kakaoId === b.place.kakaoId;
  const near = Math.abs(a.place.lat - b.place.lat) < 1e-4 && Math.abs(a.place.lng - b.place.lng) < 1e-4;
  return near && a.place.name === b.place.name;
}
export const blockKey = (b) => regionKey(b.sidoCode, b.gugunCode);

// ---------------------------------------------------------------- 출발지·귀가지 (CUSTOM_PLACES_PLAN.md 4절, 3-2)

/** 귀가 방식 : 출발지로 · 다른 곳 · 편도(없음) */
export const RETURN_MODES = { SAME: '출발지로', PLACE: '다른 곳', NONE: '편도' };
/** 출발지·귀가지 가짜 블록 uid — 귀가 교통편은 transits.RETURN (첫 블록으로 오는 교통편은 그 블록 uid 그대로) */
export const ORIGIN = 'ORIGIN';
export const RETURN = 'RETURN';
/** 귀가지 위치 (없으면 null) */
export function returnPlace(s) {
  const m = s?.returnMode || 'SAME';
  if (m === 'SAME') return s?.origin || null;
  return m === 'PLACE' ? s?.returnTo || null : null;
}
/** /api/places 결과 → 출발지·귀가지 위치 (종류 HOME, 지역 이름은 화면 표시용 — 서버가 DB 이름으로 다시 채운다) */
export function endpointFromPlace(r) {
  return {
    name: String(r.name || '').trim().slice(0, 100), addr: r.addr || null, lat: r.lat, lng: r.lng,
    sidoCode: r.sidoCode, gugunCode: r.gugunCode ?? null, kind: 'HOME', kakaoId: r.kakaoId || null,
    sidoName: r.sidoName || null, gugunName: r.gugunName || null,
  };
}
/** 출발지·귀가지 → 일정 계산용 가짜 장소 (uid "@origin" · "@return", 머묾 0분) */
export function endpointItem(p, which) {
  return {
    uid: which === ORIGIN ? '@origin' : '@return', endpoint: which, attractionNo: null, place: p, title: p.name, firstImage1: null,
    latitude: p.lat, longitude: p.lng, contentTypeId: null, areaCode: p.sidoCode, siGunGuCode: p.gugunCode ?? null,
    sidoName: p.sidoName || '', gugunName: p.gugunName || '', visitTime: null, stayMinutes: 0, cost: null, memo: null, pinned: true, legMode: null,
  };
}
/**
 * 출발지·귀가지를 붙인 Day 배열 (원본 유지) — 구간·일정·교통편 연결을 기존 블록 규칙 그대로 계산하려고.
 * 출발지 : 첫 블록이 있는 Day 맨 앞. 첫 블록과 같은 지역이면 그 블록 맨 앞 장소로, 아니면 가짜 블록(uid ORIGIN)
 * 귀가지 : 마지막 블록이 있는 Day 맨 뒤. 마지막 블록과 같은 지역이면 그 블록 맨 뒤 장소로, 아니면 가짜 블록(uid RETURN)
 * 블록이 하나도 없으면 붙이지 않는다
 */
export function withEndpoints(days, s) {
  const o = s?.origin || null;
  const r = returnPlace(s);
  const first = days.findIndex((bs) => bs.length);
  if ((!o && !r) || first < 0) return days;
  let last = days.length - 1;
  while (!days[last].length) last -= 1;
  const out = days.map((bs) => bs.slice());
  const attach = (p, which, d, atStart) => {
    const it = endpointItem(p, which);
    // 귀가 구간(같은 지역)의 이동 방법은 계획에 둔다 — 장소처럼 "도착 장소의 legMode·legChoice" 로 읽히게
    if (which === RETURN) Object.assign(it, { legMode: s.returnLegMode || null, legChoice: s.returnLegChoice || null });
    const bs = out[d];
    const i = atStart ? 0 : bs.length - 1;
    const blk = bs[i];
    if (blockKey(blk) === placeKey(it)) {
      bs[i] = { ...blk, items: atStart ? [it, ...blk.items] : [...blk.items, it] };
      return;
    }
    const pseudo = { ...newBlock(it), uid: which, endpoint: which, items: [it] };
    if (atStart) bs.unshift(pseudo); else bs.push(pseudo);
  };
  if (o) attach(o, ORIGIN, first, true);
  if (r) attach(r, RETURN, last, false);
  return out;
}
/** withEndpoints 결과의 블록마다 prevBlock → { 블록 uid → 연결 } */
export function linksByUid(aug) {
  const out = {};
  aug.forEach((bs, d) => bs.forEach((b, i) => { out[b.uid] = prevBlock(aug, d, i); }));
  return out;
}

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
  const area = placeArea(place);
  const city = (Number(area.areaCode) || 0) <= CITY_MAX_CODE;
  return {
    uid: newUid(), sidoCode: Number(area.areaCode) || 0, gugunCode: city ? null : area.siGunGuCode ?? null,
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

/** 경비 값 : 0 이상 정수, 모르면 null */
const costValue = (v) => (v == null || !Number.isFinite(Number(v)) ? null : Math.max(0, Math.round(Number(v))));

/**
 * 저장 요청 본문 : regions(Day·순서대로) + items(regionIdx) + transits(toRegionIdx, 연결 카드가 있는 블록만).
 * extras : 화면에서 계산한 경비 값 { moveFare, moveFarePublic, parkingCost } (목록 합계용, utils/planCost) — 없으면 null
 */
export function buildPlanBody(s, extras = {}) {
  const regions = [];
  const items = [];
  const transits = [];
  // 연결은 출발지·귀가지를 붙인 상태로 본다 (출발지 → 첫 블록 교통편 · 귀가 교통편)
  const links = linksByUid(withEndpoints(s.days, s));
  const json = (v) => (v ? (typeof v === 'string' ? v : JSON.stringify(v)) : null);
  const wireTransit = (t, idx) => {
    const { toRegionIdx: _drop, ...rest } = t;
    return { ...rest, inChoice: json(t.inChoice), outChoice: json(t.outChoice), toRegionIdx: idx };
  };
  s.days.forEach((blocks, di) => blocks.forEach((b) => {
    const idx = regions.length;
    const t = s.transits?.[b.uid];
    const link = links[b.uid];
    if (t && link?.prev && !link.same) transits.push(wireTransit(t, idx));
    regions.push({ uid: b.uid, dayNo: di + 1, sidoCode: b.sidoCode, gugunCode: b.gugunCode ?? null, mode: b.mode || null });
    b.items.forEach((it) => items.push({
      uid: it.uid, dayNo: di + 1, regionIdx: idx, attractionNo: it.place ? null : it.attractionNo, place: it.place || null,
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
    origin: s.origin || null, returnMode: s.returnMode || 'SAME', returnTo: s.returnMode === 'PLACE' ? s.returnTo || null : null,
    returnLegMode: s.returnLegMode || null, returnLegChoice: json(s.returnLegChoice),
    regions, items, transits,
    // 귀가 교통편 : 귀가지가 마지막 블록과 다른 지역일 때만 (연결 카드가 있을 때)
    returnTransit: links[RETURN] && s.transits?.[RETURN] ? wireTransit(s.transits[RETURN], null) : null,
    moveFare: costValue(extras.moveFare), moveFarePublic: costValue(extras.moveFarePublic), parkingCost: costValue(extras.parkingCost),
  };
}

/** Day 수가 바뀔 때 Day 별 출발 시각 목록 길이를 맞춘다 (null = 계획의 하루 시작) */
export const fitDayStarts = (list, n) => Array.from({ length: n }, (_, d) => list?.[d] || null);
