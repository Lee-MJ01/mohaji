import { haversineKm } from './geo';
import { prevBlock } from './plan';

/** "가까우면 도보" 기준 (직선 800m) — 서버 TravelEstimator 와 같은 값 */
export const AUTO_WALK_KM = 0.8;

const FACTOR = { WALK: 1.25, CAR: 1.35, TRANSIT: 1.3 };

const hasXY = (p) => p && p.latitude != null && p.longitude != null;
export const legKm = (a, b) => (hasXY(a) && hasXY(b) ? haversineKm([a.latitude, a.longitude], [b.latitude, b.longitude]) : null);

/** 직선거리로 이동 시간(분) 추정 — 서버 TravelEstimator.minutes 와 같은 식 */
export function estimateMinutes(km, mode) {
  const road = km * (FACTOR[mode] || FACTOR.TRANSIT);
  let min;
  if (mode === 'WALK') min = (road / 4.5) * 60;
  else if (mode === 'CAR') min = (road / (road < 5 ? 25 : road < 20 ? 40 : 60)) * 60 + 5;
  else min = (road / 18) * 60 + 8;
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
