import { describe, expect, it } from 'vitest';
import { addDays, buildPlanBody, daysBetween, dayKm, moveItem, resizeDays, spentTotal } from '@/utils/plan';

const item = (no, extra = {}) => ({ attractionNo: no, title: `t${no}`, ...extra });

describe('plan utils', () => {
  it('날짜 계산 : 양 끝 포함 일수와 더하기', () => {
    expect(daysBetween('2026-12-01', '2026-12-03')).toBe(3);
    expect(addDays('2026-12-30', 3)).toBe('2027-01-02');
  });

  it('같은 날 안에서 순서를 바꾼다', () => {
    const days = [[item(1), item(2), item(3)], []];
    const r = moveItem(days, { fromDay: 0, toDay: 0, oldIndex: 0, newIndex: 2 });
    expect(r[0].map((i) => i.attractionNo)).toEqual([2, 3, 1]);
    expect(days[0].map((i) => i.attractionNo)).toEqual([1, 2, 3]); // 원본은 그대로
  });

  it('Day 사이로 옮긴다', () => {
    const r = moveItem([[item(1), item(2)], [item(9)]], { fromDay: 0, toDay: 1, oldIndex: 1, newIndex: 0 });
    expect(r[0].map((i) => i.attractionNo)).toEqual([1]);
    expect(r[1].map((i) => i.attractionNo)).toEqual([2, 9]);
  });

  it('기간을 줄이면 잘린 날의 장소를 마지막 날로 합친다', () => {
    const { days, moved } = resizeDays([[item(1)], [item(2)], [item(3)]], 2);
    expect(days).toHaveLength(2);
    expect(days[1].map((i) => i.attractionNo)).toEqual([2, 3]);
    expect(moved).toBe(1);
  });

  it('기간을 늘리면 빈 날이 생긴다', () => {
    expect(resizeDays([[item(1)]], 3).days).toHaveLength(3);
  });

  it('경비 합계와 이동 거리', () => {
    expect(spentTotal([[item(1, { cost: 1000 })], [item(2, { cost: '2500' }), item(3)]])).toBe(3500);
    const km = dayKm([item(1, { latitude: 37.5665, longitude: 126.978 }), item(2, { latitude: 35.1796, longitude: 129.0756 })]);
    expect(km).toBeGreaterThan(320);
  });

  it('저장 본문은 Day·순서를 1부터 매긴다', () => {
    const body = buildPlanBody({
      title: ' 새 여행 ', startDate: '2026-12-01', endDate: '2026-12-02', budget: 0, memo: '', isPublic: false,
      days: [[item(5)], [item(6, { cost: 0 }), item(7, { visitTime: '10:00' })]],
    });
    expect(body.title).toBe('새 여행');
    expect(body.budget).toBeNull();
    expect(body.items.map((i) => [i.dayNo, i.seq, i.attractionNo])).toEqual([[1, 1, 5], [2, 1, 6], [2, 2, 7]]);
    expect(body.items[1].cost).toBe(0);
    expect(body.items[2].visitTime).toBe('10:00');
  });
});
