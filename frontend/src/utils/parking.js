import { fmtMinutes } from './route';

/** 거리(m) → "120m" 또는 "1.2km" */
export function formatParkingDistance(meters) {
  if (meters == null || !Number.isFinite(Number(meters))) return '';
  const m = Math.max(0, Math.round(Number(meters)));
  return m < 1000 ? `${m}m` : `${(m / 1000).toFixed(1)}km`;
}

/** 주차장 예상 요금 표시 : "무료" / "예상 3,000원(2시간)" / "요금 정보 없음" */
export function formatParkingFee(lot, stayMinutes = 0) {
  if (!lot) return '요금 정보 없음';
  if (lot.fee?.free === true || lot.estimatedFee === 0) return '무료';
  if (lot.estimatedFee != null && Number.isFinite(Number(lot.estimatedFee)) && Number(lot.estimatedFee) > 0) {
    const wonText = `${Math.round(Number(lot.estimatedFee)).toLocaleString()}원`;
    const stay = Number(stayMinutes);
    return Number.isFinite(stay) && stay > 0 ? `예상 ${wonText}(${fmtMinutes(Math.round(stay))})` : `예상 ${wonText}`;
  }
  return '요금 정보 없음';
}

/** 주차장 보조 한 줄 : "120m · 예상 3,000원(2시간)" */
export function parkingMeta(lot, stayMinutes = 0) {
  return [formatParkingDistance(lot?.distance), formatParkingFee(lot, stayMinutes)].filter(Boolean).join(' · ');
}

/**
 * 해당 장소로 들어오는 이동 수단이 자동차(CAR)인지 판단한다.
 * - 직전 장소에서 오는 구간(legs[uid])이 있으면 그 구간의 실제 수단을 따른다.
 * - 블록 첫 장소(index === 0)는 역에서 오는 구간(access.out) → 지역 간 교통편(transit) → 블록/계획 기본 수단 순.
 */
export function isCarArrival(item, index, { legs = {}, access = {}, link = null, transit = null, blockMode = null, defaultMode = 'TRANSIT' } = {}) {
  if (!item || item.latitude == null || item.longitude == null) return false;
  const incoming = legs[item.uid];
  if (incoming) return incoming.res?.mode === 'CAR';
  if (index === 0) {
    if (access?.out) return access.out.res?.mode === 'CAR';
    if (link?.prev && !link.same && transit) return transit.mode === 'CAR';
    return (blockMode || defaultMode || 'TRANSIT') === 'CAR';
  }
  return false;
}

/**
 * 자동차 구간 장소들 중 주차 정보를 불러온 곳들의 가장 가까운 주차장 예상 요금 합계.
 * 저장하지 않는 화면 계산값(하단 합계용).
 */
export function sumNearestParking(carUids, parkingByUid = {}) {
  let sum = 0;
  let count = 0;
  for (const uid of carUids || []) {
    const entry = parkingByUid[uid];
    const nearest = entry?.items?.[0];
    if (nearest && nearest.estimatedFee != null && Number.isFinite(Number(nearest.estimatedFee))) {
      sum += Math.max(0, Math.round(Number(nearest.estimatedFee)));
      count += 1;
    }
  }
  return { sum, count };
}
