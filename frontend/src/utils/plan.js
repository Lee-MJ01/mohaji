import { haversineKm } from './geo';

export const DAY_MS = 86400000;
export const MAX_DAYS = 30;
export const MAX_ITEMS = 100;
export const WEEK = ['일', '월', '화', '수', '목', '금', '토'];

export const toDate = (s) => new Date(String(s).slice(0, 10) + 'T00:00:00');
export const iso = (d) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
export const addDays = (s, n) => iso(new Date(toDate(s).getTime() + n * DAY_MS));
/** 시작일~종료일의 일수 (양 끝 포함) */
export const daysBetween = (start, end) => Math.round((toDate(end) - toDate(start)) / DAY_MS) + 1;

/** 한 날의 장소들 사이 직선거리 합(km) */
export function dayKm(items) {
  let km = 0;
  for (let i = 1; i < items.length; i++) {
    const a = items[i - 1]; const b = items[i];
    if (a.latitude && b.latitude) km += haversineKm([a.latitude, a.longitude], [b.latitude, b.longitude]);
  }
  return km;
}

export const spentTotal = (days) => days.flat().reduce((a, it) => a + (Number(it.cost) || 0), 0);

/**
 * 드래그 결과를 days 배열에 반영 (같은 날 안 이동·Day 사이 이동 모두)
 * 원본을 바꾸지 않고 새 배열을 돌려준다.
 */
export function moveItem(days, { fromDay, toDay, oldIndex, newIndex }) {
  const next = days.map((d) => d.slice());
  const [it] = next[fromDay].splice(oldIndex, 1);
  if (!it) return days;
  next[toDay].splice(newIndex, 0, it);
  return next;
}

/** 기간이 줄면 잘려 나간 날의 장소를 마지막 날로 합친다. moved 는 옮겨진 장소 수 */
export function resizeDays(days, n) {
  const next = days.map((d) => d.slice());
  if (n > next.length) {
    while (next.length < n) next.push([]);
    return { days: next, moved: 0 };
  }
  if (n < next.length) {
    const moved = next.splice(n).flat();
    next[n - 1].push(...moved);
    return { days: next, moved: moved.length };
  }
  return { days: next, moved: 0 };
}

/** 저장 요청 본문 */
export function buildPlanBody(s) {
  return {
    title: s.title.trim(), startDate: s.startDate, endDate: s.endDate,
    budget: s.budget || null, memo: s.memo || null, isPublic: s.isPublic,
    items: s.days.flatMap((d, di) => d.map((it, i) => ({
      dayNo: di + 1, seq: i + 1, attractionNo: it.attractionNo,
      visitTime: it.visitTime || null, cost: it.cost ?? null, memo: it.memo || null,
    }))),
  };
}
