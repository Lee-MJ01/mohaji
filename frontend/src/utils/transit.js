import { blockKey } from './plan';

/** 연결 카드 수단 (서버 PlanTransit.MODES 와 같은 값). tago = 시간표가 있는 도시 간 교통 */
export const TRANSIT_MODES = [
  { id: 'TRAIN', em: '🚄', name: '열차', place: '역', tago: true },
  { id: 'EXPRESS', em: '🚌', name: '고속버스', place: '터미널', tago: true },
  { id: 'INTERCITY', em: '🚍', name: '시외버스', place: '터미널', tago: true },
  { id: 'AIR', em: '✈️', name: '항공', place: '공항', tago: true },
  { id: 'CAR', em: '🚗', name: '자동차', place: '', tago: false },
  { id: 'TRANSIT', em: '🚇', name: '대중교통', place: '', tago: false },
];
export const transitModeOf = (id) => TRANSIT_MODES.find((m) => m.id === id) || TRANSIT_MODES[0];

/** "2026-12-01T07:20:00" → "07:20" */
export const hhmm = (t) => (t ? String(t).slice(11, 16) : '');

/** 블록 순서가 바뀌어 고를 때의 출발·도착 지역과 맞지 않으면 true ("다시 선택 필요") */
export function transitStale(t, prev, block) {
  if (!t || !prev) return false;
  return (t.fromKey && t.fromKey !== blockKey(prev)) || (t.toKey && t.toKey !== blockKey(block));
}

/** 카드 한 줄 : "🚄 KTX 00001 · 07:20 서울 → 09:50 부산" */
export function transitLine(t) {
  const m = transitModeOf(t.mode);
  const who = [t.carrier, t.vehicleNo].filter(Boolean).join(' ');
  const from = [hhmm(t.depTime), t.fromName].filter(Boolean).join(' ');
  const to = [hhmm(t.arrTime), t.toName].filter(Boolean).join(' ');
  const route = from || to ? `${from || '?'} → ${to || '?'}` : '';
  return [`${m.em} ${who || m.name}`, route].filter(Boolean).join(' · ');
}

/** 교통편들을 도착 블록 uid 로 : 응답의 toRegionIdx 는 days 를 Day·순서대로 편 위치와 같다 */
export function transitsByBlock(days, transits = []) {
  const flat = days.flat();
  const out = {};
  transits.forEach((t) => { const b = flat[t.toRegionIdx]; if (b) out[b.uid] = { ...t }; });
  return out;
}

/** 블록의 시도 이름 (장소의 sidoName, 없으면 블록 이름) */
export const blockSido = (b) => b.items.find((it) => it.sidoName)?.sidoName || b.name;

/** 교통비 합계 (화면에 연결 카드가 있는 블록만) */
export function transitFareTotal(transits, links, days) {
  let sum = 0;
  days.forEach((bs, d) => bs.forEach((b, i) => {
    const l = links[d]?.[i];
    if (l?.prev && !l.same) sum += Number(transits[b.uid]?.fare) || 0;
  }));
  return sum;
}
