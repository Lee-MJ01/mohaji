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
  const push = (kind, a, b, block, item, extra = {}) => {
    const km = legKm(a, b);
    if (km == null) return;
    const { mode, auto } = resolveMode(item, block, plan, km);
    legs.push({ kind, key: legKey(mode, a, b), mode, auto, km, from: a, to: b, ...extra });
  };
  days.forEach((blocks, d) => blocks.forEach((block, bi) => {
    const t = plan.transits?.[block.uid];
    const link = t && TIMED.includes(t.mode) ? prevBlock(days, d, bi) : null;
    if (link?.prev && !link.same && block.items.length) {
      const last = link.prev.items[link.prev.items.length - 1];
      const fromSt = { latitude: t.fromLat, longitude: t.fromLng };
      const toSt = { latitude: t.toLat, longitude: t.toLng };
      if (last && t.fromLat != null) push('in', last, fromSt, link.prev, {}, { toUid: `in:${block.uid}`, blockUid: block.uid });
      if (t.toLat != null) push('out', toSt, block.items[0], block, {}, { toUid: `out:${block.uid}`, blockUid: block.uid });
    }
    for (let i = 1; i < block.items.length; i++) {
      const a = block.items[i - 1]; const b = block.items[i];
      push('inner', a, b, block, b, { toUid: b.uid });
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
