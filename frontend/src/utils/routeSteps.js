import { fmtMinutes } from './route';
import { won } from './format';

/**
 * 길찾기 결과를 그림으로 보이기 위한 도우미 (카카오맵·네이버지도 길찾기 결과처럼)
 * - 막대 : 단계별 시간 비율 + 수단 색 (지하철 노선색, 버스 종류색, 도보 회색, 도로)
 * - 세로 노선도 : 출발 → 타는 곳 → (몇 정거장) → 내리는 곳 → … → 도착
 */

/** 수도권 지하철 노선색 (이름에 들어 있는 말로 찾는다 — 길찾기 결과는 "수도권 3호선" / "3호선" / "신분당선" 꼴) */
const SUBWAY_COLORS = [
  ['신분당', '#D4003B'], ['수인분당', '#F5A200'], ['분당', '#F5A200'], ['경의중앙', '#77C4A3'], ['공항', '#0090D2'],
  ['경춘', '#0C8E72'], ['우이신설', '#B0CE18'], ['신림', '#6789CA'], ['서해', '#8FC31F'], ['김포', '#AD8605'],
  ['의정부', '#FDA600'], ['에버라인', '#509F22'], ['GTX', '#9A6292'], ['경강', '#0054A6'],
  ['1호선', '#0052A4'], ['2호선', '#00A84D'], ['3호선', '#EF7C1C'], ['4호선', '#00A5DE'], ['5호선', '#996CAC'],
  ['6호선', '#CD7C2F'], ['7호선', '#747F00'], ['8호선', '#E6186C'], ['9호선', '#BDB092'],
];
const SUBWAY_DEFAULT = '#4A5A8C';

/** 버스 종류색 (서울 기준 어림 : 광역·M 빨강, 4자리 지선 초록, 그 밖 간선 파랑) */
export function busColor(name) {
  const n = String(name || '').split('/')[0].trim();
  if (/^M\d|^9\d{3}|광역|직행/.test(n)) return '#E60012';
  if (/^\d{4}(-\d+)?$/.test(n)) return '#5BB025';
  if (/마을|^[가-힣]+\d+$/.test(n)) return '#53B332';
  return '#3D5BAB';
}

export function subwayColor(name) {
  const n = String(name || '');
  const hit = SUBWAY_COLORS.find(([k]) => n.includes(k));
  return hit ? hit[1] : SUBWAY_DEFAULT;
}

const WALK = '#B8B0A6';
const ROAD_HIGHWAY = '#2F6FDB';
const ROAD = '#7C8FA3';

export function stepColor(st) {
  switch (st.type) {
    case 'SUBWAY': return subwayColor(st.name);
    case 'BUS': case 'EXPRESSBUS': case 'INTERCITYBUS': return busColor(st.name);
    case 'WALKING': return WALK;
    case 'ROAD': return /고속도로|순환|도시고속/.test(st.name || '') ? ROAD_HIGHWAY : ROAD;
    case 'TRAIN': return '#1E3A8A';
    case 'AIRPLANE': return '#0EA5E9';
    default: return '#9A8C7E';
  }
}

export const STEP_EM = { ROAD: '🛣', BUS: '🚌', SUBWAY: '🚇', WALKING: '🚶', TRAIN: '🚆', EXPRESSBUS: '🚌', INTERCITYBUS: '🚌', AIRPLANE: '✈' };

/** 막대·뱃지에 쓸 짧은 이름 : "수도권 3호선" → "3호선", 버스 "5005/5007" → "5005", 도로는 그대로 */
export function shortName(st) {
  if (st.type === 'WALKING') return '도보';
  const n = String(st.name || '').split('/')[0].trim();
  if (st.type === 'SUBWAY') return n.replace(/^(수도권|부산|대구|광주|대전)\s*/, '') || '지하철';
  if (st.type === 'ROAD') return n.replace(/고속도로$/, '고속');
  return n || (st.type === 'BUS' ? '버스' : '');
}

/** 짧은 걷기(1분 이하)는 막대·노선도에서 뺀다 — 환승 통로 같은 것 */
export const visibleSteps = (o) => (o?.steps || []).filter((st) => st.type !== 'WALKING' || st.minutes >= 2);

/**
 * 막대 조각 [{ color, pct, label, title, walk }] — 폭은 시간 비율(작은 조각도 보이게 최소 폭)
 * 시간이 모두 0이면 거리 비율
 */
export function barSegments(o, minPct = 7) {
  const steps = visibleSteps(o);
  if (!steps.length) return [];
  const w = steps.map((st) => Math.max(st.minutes || 0, 0));
  const useMeters = w.every((x) => x === 0);
  const vals = useMeters ? steps.map((st) => Math.max(st.meters || 0, 1)) : w.map((x) => Math.max(x, 1));
  const sum = vals.reduce((a, b) => a + b, 0);
  let pcts = vals.map((v) => Math.max((v / sum) * 100, minPct));
  const over = pcts.reduce((a, b) => a + b, 0);
  pcts = pcts.map((p) => (p / over) * 100);
  return steps.map((st, i) => ({
    color: stepColor(st),
    pct: Math.round(pcts[i] * 10) / 10,
    label: st.type === 'WALKING' ? `${st.minutes}분` : shortName(st),
    title: `${STEP_EM[st.type] || ''} ${st.type === 'WALKING' ? '도보' : st.name || ''} ${fmtMinutes(st.minutes)}`.trim(),
    walk: st.type === 'WALKING',
  }));
}

const km = (m) => (m ? `${(m / 1000).toFixed(m >= 10000 ? 0 : 1)}km` : '');

/**
 * 세로 노선도 줄 [{ kind: 'node' | 'ride' | 'walk' | 'road', ... }]
 * node  : { name, sub, color }      — 출발·타는 곳·내리는 곳·도착 (점)
 * ride  : { color, badge, em, info } — 탄 구간 (색 굵은 선)
 * walk  : { info }                   — 걷는 구간 (점선)
 * road  : { color, name, info }      — 자동차가 지나는 큰 도로
 */
export function timelineRows(o, fromName, toName) {
  const steps = visibleSteps(o);
  const rows = [{ kind: 'node', name: fromName || '출발', sub: '출발', end: true }];
  steps.forEach((st) => {
    const color = stepColor(st);
    if (st.type === 'WALKING') {
      rows.push({ kind: 'walk', info: `도보 ${fmtMinutes(st.minutes)}${st.meters ? ` · ${st.meters >= 1000 ? km(st.meters) : `${st.meters}m`}` : ''}` });
      return;
    }
    if (st.type === 'ROAD') {
      rows.push({ kind: 'road', color, name: st.name, info: [fmtMinutes(st.minutes), km(st.meters)].filter(Boolean).join(' · ') });
      return;
    }
    const prev = rows[rows.length - 1];
    // 내린 곳에서 바로 갈아타면 점 하나로 (같은 역 이름)
    if (st.from && !(prev.kind === 'node' && prev.name === st.from && !prev.end)) {
      rows.push({ kind: 'node', name: st.from, sub: '타기', color });
    } else if (prev.kind === 'node' && !prev.end) {
      prev.sub = '갈아타기';
      prev.color = color;
    }
    rows.push({
      kind: 'ride', color, em: STEP_EM[st.type] || '•', badge: shortName(st),
      info: [st.stops ? `${st.stops}정거장` : '', fmtMinutes(st.minutes)].filter(Boolean).join(' · '),
      all: String(st.name || '').includes('/') ? st.name.split('/').join(', ') : '',
    });
    if (st.to) rows.push({ kind: 'node', name: st.to, sub: '내리기', color });
  });
  rows.push({ kind: 'node', name: toName || '도착', sub: '도착', end: true });
  return rows;
}

/** 카드 윗줄 정보 : 환승·걷기·요금(통행료)·거리 */
export function optionMeta(o) {
  const car = o.mode === 'CAR';
  return [
    o.transfers != null && !car ? (o.transfers ? `환승 ${o.transfers}회` : '환승 없음') : '',
    o.walkMinutes != null && !car ? `도보 ${fmtMinutes(o.walkMinutes)}` : '',
    o.fare ? `${car ? '통행료 ' : ''}${won(o.fare)}` : '',
    o.meters ? km(o.meters) : '',
  ].filter(Boolean);
}
