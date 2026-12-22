import { haversineKm } from './geo';
import { prevBlock } from './plan';

/** "가까우면 도보" 기준 (직선 800m) — 서버 TravelEstimator 와 같은 값 */
export const AUTO_WALK_KM = 0.8;

const FACTOR = { WALK: 1.25, CAR: 1.35, TRANSIT: 1.3 };

const hasXY = (p) => p && p.latitude != null && p.longitude != null;
export const legKm = (a, b) => (hasXY(a) && hasXY(b) ? haversineKm([a.latitude, a.longitude], [b.latitude, b.longitude]) : null);

const HOTEL = 32;
const pt = (p) => (hasXY(p) ? { lat: p.latitude, lng: p.longitude } : null);
const station = (lat, lng) => (lat != null && lng != null ? { lat, lng } : null);
const lastXY = (items) => pt([...items].reverse().find(hasXY));

/**
 * Day 전체 순서 최적화용 블록 앞뒤 위치 { start, end } (모르면 null — 서버는 start 가 없으면 첫 장소를 고정)
 * start : 이 블록으로 오는 교통편의 도착역 · (교통편이 없으면) 같은 Day 앞 블록 마지막 장소 · (Day 첫 블록이면) 전날 마지막이 숙소일 때 그 숙소
 * end   : 다음 블록으로 가는 교통편의 출발역 · (교통편이 없으면) 다음 블록 첫 장소
 * 교통편이 있는데 역 위치를 모르면 그쪽은 null (다른 도시 장소를 기준으로 삼지 않는다)
 * ends { origin: {lat,lng} — 여행 첫 블록(교통편 없을 때)의 start, ret: {lat,lng}|null — 여행 마지막 블록의 end (귀가 교통편 출발역 또는 귀가지) }
 */
export function blockAnchors(days, d, b, transits = {}, ends = {}) {
  const day = days[d] || [];
  const blk = day[b];
  if (!blk) return { start: null, end: null };
  const all = days.flat();
  const t = transits[blk.uid];
  let start = null;
  if (t) start = station(t.toLat, t.toLng);
  else if (b > 0) start = lastXY(day[b - 1].items);
  else if (d > 0) {
    const prevItems = (days[d - 1] || []).flatMap((x) => x.items);
    const last = prevItems[prevItems.length - 1];
    if (last && Number(last.contentTypeId) === HOTEL) start = pt(last);
  }
  // 여행 첫 블록은 출발지에서, 마지막 블록은 귀가지(또는 귀가 교통편 출발역)로
  if (!t && all[0] === blk && ends.origin) start = ends.origin;
  const next = day[b + 1];
  let end = null;
  if (next) {
    const nt = transits[next.uid];
    end = nt ? station(nt.fromLat, nt.fromLng) : pt(next.items.find(hasXY));
  } else if (all[all.length - 1] === blk && ends.ret !== undefined) end = ends.ret;
  return { start, end };
}

/** 도로 거리 구간별 [여기까지 km, 속도 km/h]. 구간마다 따로 더해 거리가 늘면 시간도 반드시 늘어난다 */
const CAR_BANDS = [[5, 25], [20, 40], [60, 70], [150, 90], [Infinity, 100]];
const TRANSIT_BANDS = [[20, 18], [Infinity, 40]];
function banded(road, bands) {
  let min = 0; let from = 0;
  for (const [to, speed] of bands) {
    if (road <= from) break;
    min += ((Math.min(road, to) - from) / speed) * 60;
    from = to;
  }
  return min;
}

/** 직선거리로 이동 시간(분) 추정 — 서버 TravelEstimator.minutes 와 같은 식 */
export function estimateMinutes(km, mode) {
  const road = km * (FACTOR[mode] || FACTOR.TRANSIT);
  let min;
  if (mode === 'WALK') min = (road / 4.5) * 60;
  else if (mode === 'CAR') min = banded(road, CAR_BANDS) + 5;
  else min = banded(road, TRANSIT_BANDS) + 8;
  return Math.max(1, Math.ceil(min));
}

/**
 * 구간 수단 : 장소에 직접 고른 수단(legMode) → "가까우면 도보" → 블록 수단 → 계획 기본값.
 * 반환 { mode, auto } — auto 는 직접 고른 것이 아니라 상속·자동 규칙으로 정해졌는지
 */
export function resolveMode(item, block, plan, km) {
  if (item.legMode) return { mode: item.legMode, auto: false };
  if (plan.autoWalk !== false && km != null && km <= AUTO_WALK_KM) return { mode: 'WALK', auto: true };
  return { mode: block.mode || plan.defaultMode || 'TRANSIT', auto: true };
}

const r5 = (v) => Number(v).toFixed(5);
export const legKey = (mode, a, b) => `${mode}:${r5(a.latitude)},${r5(a.longitude)}>${r5(b.latitude)},${r5(b.longitude)}`;

const TIMED = ['TRAIN', 'EXPRESS', 'INTERCITY', 'AIR'];

/** 출발·도착 좌표만으로 만든 구간 표시 (고른 경로가 아직 이 구간 것인지 확인) */
export const ftKey = (a, b) => `${r5(a.latitude)},${r5(a.longitude)}>${r5(b.latitude)},${r5(b.longitude)}`;

/** 저장된 JSON 문자열 → 고른 경로 객체 (깨졌으면 null) */
export function parseChoice(v) {
  if (!v) return null;
  if (typeof v === 'object') return v;
  try { return JSON.parse(v); } catch { return null; }
}

/** 경로 후보 하나 → 저장할 고른 경로 (ft 로 구간을 묶어 둔다) */
export const toChoice = (opt, leg) => ({
  ft: ftKey(leg.from, leg.to), mode: opt.mode, label: opt.label, minutes: opt.minutes, meters: opt.meters,
  fare: opt.fare ?? null, taxiFare: opt.taxiFare ?? null, transfers: opt.transfers ?? null, walkMinutes: opt.walkMinutes ?? null,
  steps: (opt.steps || []).map((s) => ({ type: s.type, name: s.name, from: s.from, to: s.to, minutes: s.minutes, stops: s.stops })),
  path: opt.path || [],
});

/** 고른 경로가 지금 구간 것이면 그 값, 아니면 자동 (구간 결과 또는 추정) */
export function effectiveLeg(leg, routeLegs) {
  const c = leg.choice;
  if (c) return { ...c, estimated: false, chosen: true };
  return routeLegs.get(leg);
}

const RIDE_EM = { SUBWAY: '🚇', BUS: '🚌' };
/** 경로 요약 : 대중교통 "🚇3호선 → 🚌7212", 자동차·도보는 라벨 ("추천", "최단 경로") */
export function routeSummary(r) {
  const rides = (r?.steps || []).filter((s) => s.type !== 'WALKING' && s.name);
  if (rides.length) return rides.map((s) => `${RIDE_EM[s.type] || ''}${s.name}`).join(' → ');
  return r?.label && r.label !== '추정' ? r.label : '';
}

const STEP_EM = { SUBWAY: '🚇', BUS: '🚌', WALKING: '🚶' };
/**
 * 고른 경로의 단계를 한 줄씩 : ["🚶 걷기 4분", "🚇 3호선 · 경복궁 ~ 안국 · 2정거장", ...]
 * 한 줄로 이어 쓰면 읽기 어려워 단계마다 줄을 나눈다 (화면은 줄 사이를 ↓ 로 잇는다). 단계가 없으면 []
 */
export function routeStepLines(r) {
  return (r?.steps || []).filter((st) => st.type !== 'WALKING' || st.minutes > 0).map((st) => {
    if (st.type === 'WALKING') return `🚶 걷기 ${fmtMinutes(st.minutes)}`;
    const span = st.from && st.to ? `${st.from} ~ ${st.to}` : st.from || st.to || '';
    return [`${STEP_EM[st.type] || '🚏'} ${st.name || '노선'}`, span, st.stops ? `${st.stops}정거장` : ''].filter(Boolean).join(' · ');
  });
}

/**
 * 구간 목록.
 * - 블록 안 이웃 장소 사이 : { kind: 'inner', toUid = 도착 장소 uid } (구간 칩을 그 장소 위에 그린다)
 * - 역까지 가는 길 (plan.transits 의 열차·버스·항공에 역 좌표가 있을 때) :
 *   { kind: 'in',  앞 블록 마지막 장소(전날 숙소 포함) → 출발역, 수단은 앞 블록 기준 }
 *   { kind: 'out', 도착역 → 이 블록 첫 장소, 수단은 이 블록 기준 }  — toUid = "in:블록uid" / "out:블록uid", blockUid
 * 공통 { key, mode, auto, km, from, to }
 */
export function buildLegs(days, plan) {
  const legs = [];
  const push = (kind, a, b, block, item, extra = {}, saved = null) => {
    const km = legKm(a, b);
    if (km == null) return;
    // 고른 경로가 이 구간(출발·도착 좌표) 것이면 그 수단, 아니면 자동 (장소 순서가 바뀌면 자동으로 돌아간다)
    const c = parseChoice(saved);
    const choice = c && c.ft === ftKey(a, b) ? c : null;
    const { mode, auto } = choice ? { mode: choice.mode, auto: false } : resolveMode(item, block, plan, km);
    legs.push({ kind, key: legKey(mode, a, b), mode, auto, km, from: a, to: b, choice, ...extra });
  };
  days.forEach((blocks, d) => blocks.forEach((block, bi) => {
    const t = plan.transits?.[block.uid];
    const link = t && TIMED.includes(t.mode) ? prevBlock(days, d, bi) : null;
    if (link?.prev && !link.same && block.items.length) {
      const last = link.prev.items[link.prev.items.length - 1];
      const fromSt = { latitude: t.fromLat, longitude: t.fromLng };
      const toSt = { latitude: t.toLat, longitude: t.toLng };
      fromSt.title = t.fromName; toSt.title = t.toName;
      if (last && t.fromLat != null) push('in', last, fromSt, link.prev, {}, { toUid: `in:${block.uid}`, blockUid: block.uid }, t.inChoice);
      if (t.toLat != null) push('out', toSt, block.items[0], block, {}, { toUid: `out:${block.uid}`, blockUid: block.uid }, t.outChoice);
    }
    for (let i = 1; i < block.items.length; i++) {
      const a = block.items[i - 1]; const b = block.items[i];
      push('inner', a, b, block, b, { toUid: b.uid }, b.legChoice);
    }
  }));
  return legs;
}

/** 서버 결과가 아직 없을 때 화면에 먼저 보여 줄 추정값 */
export const estimateLeg = (leg) => ({
  mode: leg.mode, minutes: estimateMinutes(leg.km, leg.mode), meters: Math.round(leg.km * (FACTOR[leg.mode] || 1.3) * 1000),
  fare: null, path: [[leg.from.latitude, leg.from.longitude], [leg.to.latitude, leg.to.longitude]], estimated: true,
});

/** 120 → "2시간", 75 → "1시간 15분", 12 → "12분" */
export function fmtMinutes(min) {
  const h = Math.floor(min / 60); const m = min % 60;
  if (!h) return `${m}분`;
  return m ? `${h}시간 ${m}분` : `${h}시간`;
}

/**
 * 순서를 바꾼 뒤 알림 문구 : 화면 아래 "이동" 합계와 같은 값(구간 결과)의 전후 차이.
 * 하나라도 추정 구간이 섞이면 "약". 최적화는 추정식으로 고르므로 실제 길찾기로는 늘 수도 있어 그대로 알린다.
 */
export function moveChangeText(before, after) {
  const sum = (rs) => rs.reduce((a, r) => a + r.minutes, 0);
  const diff = sum(before) - sum(after);
  const about = [...before, ...after].some((r) => r.estimated) ? '약 ' : '';
  if (diff === 0) return about ? '이동 시간은 거의 같아요' : '이동 시간은 같아요';
  return `이동 ${about}${fmtMinutes(Math.abs(diff))} ${diff > 0 ? '줄어요' : '늘어요'}`;
}
