import { parkingApi } from '@/api/parking';

// 주변 주차장 결과 캐시 : 장소 패널(StopParking)과 계획 경비 합계(자동 불러오기)가 함께 쓴다.
// 좌표(소수 4자리)·체류 시간(분)이 같으면 같은 결과. 실시간(live) 결과만 담는다.
const cache = new Map();

export const parkingStay = (stay) => Math.max(0, Math.round(Number(stay) || 0));
export const parkingKey = (item, stay) =>
  `${Number(item.latitude).toFixed(4)},${Number(item.longitude).toFixed(4)}|${parkingStay(stay)}`;

export const cachedParking = (key) => cache.get(key) || null;

/** { live, items } — 캐시에 있으면 그 값, 없으면 서버에서 (실패하면 예외) */
export async function fetchParking(item, stay) {
  const key = parkingKey(item, stay);
  const hit = cache.get(key);
  if (hit) return hit;
  const res = await parkingApi.near({ lat: item.latitude, lng: item.longitude, stay: parkingStay(stay) });
  const normalized = { live: !!res?.live, items: Array.isArray(res?.items) ? res.items : [] };
  if (normalized.live) cache.set(key, normalized);
  return normalized;
}

export function clearParkingCache() {
  cache.clear();
}
