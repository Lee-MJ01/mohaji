import { won } from './format';
import { ORIGIN, RETURN } from './plan';
import { transitModeOf } from './transit';

// 계획 경비 (1인 기준) = 장소 비용 + 도시 간 교통편 요금 + 시내 이동 요금(대중교통 요금·자동차 통행료) + 주차비(추정)
// 편집 화면·보기 화면·저장 값(목록 합계)이 모두 이 규칙을 쓴다.

/** 출발지·귀가지 쪽 교통편이 붙는 블록 uid (첫 블록으로 오는 교통편의 도착 블록 · 귀가 가짜 블록) */
export function endpointBlockUids(aug, augLinks) {
  const out = new Set();
  aug.forEach((bs, d) => bs.forEach((b, i) => {
    if (b.uid === RETURN || augLinks[d]?.[i]?.prev?.uid === ORIGIN) out.add(b.uid);
  }));
  return out;
}

/** 출발지·귀가지와 이어진 구간인지 (남에게 보여 줄 때는 빠지는 구간) */
export const isEndpointLeg = (leg, endpointBlocks) => leg.from?.uid === '@origin' || leg.to?.uid === '@return'
  || (leg.kind !== 'inner' && endpointBlocks.has(leg.blockUid));

/**
 * 시내 이동 요금 합계 { all, open, estimated } — all = 전체, open = 출발지·귀가지 구간을 뺀 값(공개 목록용),
 * estimated = 길찾기 결과를 아직 못 받아 요금을 모르는 구간이 있음
 */
export function legFareTotals(legs, resOf, endpointBlocks = new Set()) {
  let all = 0; let open = 0; let estimated = false;
  legs.forEach((leg) => {
    const r = resOf(leg);
    if (!r) return;
    if (r.estimated) estimated = true;
    const fare = Number(r.fare) || 0;
    all += fare;
    if (!isEndpointLeg(leg, endpointBlocks)) open += fare;
  });
  return { all, open, estimated };
}

/**
 * 요금이 경비에 들어가지 않은 지역 간 이동 수 : 교통편을 안 골랐거나,
 * 열차·버스·항공을 "편 없이 저장"해 요금이 없는 연결 (자동차·대중교통은 요금 0 이 정상일 수 있어 세지 않는다)
 */
export function unpricedLinkCount(transits, links, days) {
  let n = 0;
  days.forEach((bs, d) => bs.forEach((b, i) => {
    const l = links[d]?.[i];
    if (!l?.prev || l.same) return;
    const t = transits[b.uid];
    if (!t || (transitModeOf(t.mode).tago && t.fare == null)) n += 1;
  }));
  return n;
}

/** 경비 합계 { places, intercity, local, parking, total, about } — 주차비가 들어가면 추정("약") */
export function planCost({ places = 0, intercity = 0, local = 0, parking = 0 }) {
  return { places, intercity, local, parking, total: places + intercity + local + parking, about: parking > 0 };
}

/** "약 123,000원" 또는 "123,000원" */
export const costText = (c) => `${c.about ? '약 ' : ''}${won(c.total)}`;

/** 내역 한 줄 : "장소 30,000원 · 도시 간 교통 59,800원 · 시내 교통 4,500원 · 주차 약 6,000원" (0원 항목은 뺀다) */
export function costBreakdownText(c) {
  return [
    c.places ? `장소 ${won(c.places)}` : '',
    c.intercity ? `도시 간 교통 ${won(c.intercity)}` : '',
    c.local ? `시내 교통 ${won(c.local)}` : '',
    c.parking ? `주차 약 ${won(c.parking)}` : '',
  ].filter(Boolean).join(' · ');
}
