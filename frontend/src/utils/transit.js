import { blockKey } from './plan';
import { transitApi } from '@/api/transit';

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

/**
 * 교통편을 다시 골라야 하는 이유 : 'region' = 블록 순서가 바뀌어 출발·도착 지역이 다름,
 * 'date' = 계획 날짜가 바뀌었거나 블록을 다른 Day 로 옮겨 출발·도착 날짜가 그 Day(dayIso) 와 맞지 않음
 * (전날 밤 출발·그날 도착은 맞는 것으로 본다), 문제없으면 null
 */
export function transitStaleReason(t, prev, block, dayIso) {
  if (!t || !prev) return null;
  if ((t.fromKey && t.fromKey !== blockKey(prev)) || (t.toKey && t.toKey !== blockKey(block))) return 'region';
  if (dayIso && t.depTime) {
    const dep = String(t.depTime).slice(0, 10);
    const arr = t.arrTime ? String(t.arrTime).slice(0, 10) : dep;
    if (dep !== dayIso && arr !== dayIso) return 'date';
  }
  return null;
}
/** 다시 선택 필요 여부 (이유는 transitStaleReason) */
export const transitStale = (t, prev, block, dayIso) => !!transitStaleReason(t, prev, block, dayIso);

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

const TIMED = ['TRAIN', 'EXPRESS', 'INTERCITY', 'AIR'];
/** 시각 있는 도시 간 교통(역·터미널·공항이 있는 수단)인데 좌표가 하나라도 비었는지 */
export const needsCoords = (t) => !!t && TIMED.includes(t.mode) && ((t.fromName && t.fromLat == null) || (t.toName && t.toLat == null));

/**
 * 역·터미널·공항 좌표를 찾아 붙인 새 교통편 (출발역은 앞 블록 마지막 장소 근처, 도착역은 이 블록 첫 장소 근처).
 * 이미 있는 좌표는 그대로 두고, 못 찾으면 null — 화면에서 "다시 찾기"
 */
export async function locateTransit(t, fromBlock, toBlock) {
  if (!t || !TIMED.includes(t.mode)) return t;
  const nearOf = (b, last) => (last ? [...(b?.items || [])].reverse() : (b?.items || [])).find((it) => it.latitude != null);
  const find = async (name, near) => {
    if (!name) return null;
    try {
      const r = await transitApi.locate({ mode: t.mode, name, lat: near?.latitude, lng: near?.longitude });
      return r.found ? r : null;
    } catch {
      return null;
    }
  };
  const [f, to] = await Promise.all([
    t.fromLat != null ? { lat: t.fromLat, lng: t.fromLng } : find(t.fromName, nearOf(fromBlock, true)),
    t.toLat != null ? { lat: t.toLat, lng: t.toLng } : find(t.toName, nearOf(toBlock, false)),
  ]);
  return { ...t, fromLat: f?.lat ?? null, fromLng: f?.lng ?? null, toLat: to?.lat ?? null, toLng: to?.lng ?? null };
}
