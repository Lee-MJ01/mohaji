import { legKm } from './route';

const TIMED = ['TRAIN', 'EXPRESS', 'INTERCITY', 'AIR'];

/** 교통편 탑승 시간(분) : 소요 시간 → 출발·도착 시각 차이 → 모름(null). 역 대기 여유는 넣지 않는다 */
export function rideMinutes(t) {
  if (!t) return null;
  if (t.minutes != null) return Number(t.minutes);
  if (t.depTime && t.arrTime) {
    const diff = Math.round((new Date(t.arrTime) - new Date(t.depTime)) / 60000);
    if (Number.isFinite(diff)) return diff < 0 ? diff + 1440 : diff;
  }
  return null;
}

/**
 * 하단 "이동" 합계 — 화면에 보이는 이동 시간을 그대로 더한 값.
 *   시내 : 블록 안 장소 사이 · 역↔장소 · 출발지/귀가지 구간 (legs, 고른 경로가 있으면 그 값)
 *   도시 간 : 연결 카드의 교통편 탑승 시간. 교통편이 없거나 시간을 모르면 자동차 추정(gapMinutes)
 * km 도 같은 구간의 직선거리 합 (도시 간은 역·터미널·공항 사이, 좌표가 없으면 앞 블록 마지막 → 첫 장소).
 * @returns { minutes, localMinutes, intercityMinutes, km, estimated }
 */
export function moveTotals({ legs, resOf, days, links, transits = {}, gapMinutes = () => 0 }) {
  let localMinutes = 0; let intercityMinutes = 0; let km = 0; let estimated = false;
  legs.forEach((leg) => {
    const r = resOf(leg);
    localMinutes += r?.minutes || 0;
    if (!r || r.estimated) estimated = true;
    km += leg.km || 0;
  });
  days.forEach((bs, d) => bs.forEach((b, i) => {
    const l = links[d]?.[i];
    if (!l?.prev || l.same) return;
    const t = transits[b.uid];
    const ride = rideMinutes(t);
    if (ride == null) estimated = true;
    intercityMinutes += ride ?? (gapMinutes(b.uid) || 0);
    const last = l.prev.items[l.prev.items.length - 1];
    const stationKm = t && TIMED.includes(t.mode) && t.fromLat != null && t.toLat != null
      ? legKm({ latitude: t.fromLat, longitude: t.fromLng }, { latitude: t.toLat, longitude: t.toLng }) : null;
    km += stationKm ?? legKm(last, b.items[0]) ?? 0;
  }));
  return { minutes: localMinutes + intercityMinutes, localMinutes, intercityMinutes, km, estimated };
}
