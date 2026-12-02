import { describe, expect, it } from 'vitest';
import {
  addDays, buildPlanBody, dayKm, daysBetween, daysFromDetail, moveBlock, moveItem, newBlock, normalizeDays, placeRegionName,
  prevBlock, regionKey, resizeDays, spentTotal,
} from '@/utils/plan';

// 서울(1)·부산(6)은 시 단위, 경북(35) 경주시(2)는 시·군 단위
const SEOUL = { areaCode: 1, siGunGuCode: 3, sidoName: '서울', gugunName: '강남구' };
const BUSAN = { areaCode: 6, siGunGuCode: 1, sidoName: '부산', gugunName: '강서구' };
const GYEONGJU = { areaCode: 35, siGunGuCode: 2, sidoName: '경상북도', gugunName: '경주시' };

const item = (no, area = SEOUL, extra = {}) => ({ attractionNo: no, title: `t${no}`, uid: no, ...area, ...extra });
const block = (area, ...items) => ({ ...newBlock(area), items });
const nos = (b) => b.items.map((i) => i.attractionNo);

describe('plan utils', () => {
  it('날짜 계산 : 양 끝 포함 일수와 더하기', () => {
    expect(daysBetween('2026-12-01', '2026-12-03')).toBe(3);
    expect(addDays('2026-12-30', 3)).toBe('2027-01-02');
  });

  it('지역 키 : 특별·광역시·세종은 시 단위, 도는 시·군 단위 (서버 RegionKey 와 같은 규칙)', () => {
    expect(regionKey(1, 3)).toBe(regionKey(1, 24));
    expect(regionKey(8, 1)).toBe('8');
    expect(regionKey(35, 2)).not.toBe(regionKey(35, 23));
    expect(placeRegionName(SEOUL)).toBe('서울');
    expect(placeRegionName(GYEONGJU)).toBe('경주시');
    expect(newBlock(SEOUL).gugunCode).toBeNull();
    expect(newBlock(GYEONGJU).gugunCode).toBe(2);
  });

  it('같은 블록 안에서 순서를 바꾼다 (원본은 그대로)', () => {
    const days = [[block(SEOUL, item(1), item(2), item(3))], []];
    const r = moveItem(days, { fromDay: 0, fromBlock: 0, toDay: 0, toBlock: 0, oldIndex: 0, newIndex: 2 });
    expect(nos(r[0][0])).toEqual([2, 3, 1]);
    expect(nos(days[0][0])).toEqual([1, 2, 3]);
  });

  it('같은 지역 블록끼리는 Day 사이로 옮기고, 빈 블록은 사라진다', () => {
    const r = moveItem([[block(SEOUL, item(1))], [block(SEOUL, item(9))]],
      { fromDay: 0, fromBlock: 0, toDay: 1, toBlock: 0, oldIndex: 0, newIndex: 0 });
    expect(r[0]).toHaveLength(0);
    expect(nos(r[1][0])).toEqual([1, 9]);
  });

  it('다른 지역 블록으로는 옮기지 않는다', () => {
    const days = [[block(SEOUL, item(1)), block(BUSAN, item(2, BUSAN))]];
    expect(moveItem(days, { fromDay: 0, fromBlock: 0, toDay: 0, toBlock: 1, oldIndex: 0, newIndex: 0 })).toBe(days);
  });

  it('블록째 옮기고, 붙게 된 같은 지역 블록은 합친다', () => {
    // 서울 → 부산 → 서울 에서 부산을 Day 2 로 옮기면 Day 1 의 서울 두 블록이 하나가 된다
    const days = [[block(SEOUL, item(1)), block(BUSAN, item(2, BUSAN)), block(SEOUL, item(3))], []];
    const r = moveBlock(days, { fromDay: 0, toDay: 1, oldIndex: 1, newIndex: 0 });
    expect(r[0]).toHaveLength(1);
    expect(nos(r[0][0])).toEqual([1, 3]);
    expect(r[1][0].name).toBe('부산');
  });

  it('normalizeDays 는 떨어진 같은 지역 블록은 그대로 둔다', () => {
    const r = normalizeDays([[block(SEOUL, item(1)), block(BUSAN, item(2, BUSAN)), block(SEOUL, item(3)), block(BUSAN)]]);
    expect(r[0].map((b) => b.name)).toEqual(['서울', '부산', '서울']);
  });

  it('앞 블록과 이어지는지 : 같은 Day 앞 블록, Day 첫 블록이면 앞 Day 의 마지막 블록', () => {
    const days = [[block(SEOUL, item(1)), block(BUSAN, item(2, BUSAN))], [], [block(BUSAN, item(3, BUSAN)), block(GYEONGJU, item(4, GYEONGJU))]];
    expect(prevBlock(days, 0, 0).prev).toBeNull();
    expect(prevBlock(days, 0, 1)).toMatchObject({ same: false });
    expect(prevBlock(days, 2, 0)).toMatchObject({ same: true });  // 빈 Day 2 를 건너뛰고 부산 → 부산 (이어서)
    expect(prevBlock(days, 2, 1).prev.name).toBe('부산');
  });

  it('기간을 줄이면 잘린 날의 블록을 마지막 날 뒤에 붙인다', () => {
    const { days, moved } = resizeDays([[block(SEOUL, item(1))], [block(SEOUL, item(2))], [block(SEOUL, item(3)), block(BUSAN, item(4, BUSAN))]], 2);
    expect(days).toHaveLength(2);
    expect(nos(days[1][0])).toEqual([2, 3]); // 같은 서울이라 합쳐짐
    expect(days[1][1].name).toBe('부산');
    expect(moved).toBe(2);
  });

  it('기간을 늘리면 빈 날이 생긴다', () => {
    expect(resizeDays([[block(SEOUL, item(1))]], 3).days).toHaveLength(3);
  });

  it('경비 합계와 이동 거리', () => {
    expect(spentTotal([[block(SEOUL, item(1, SEOUL, { cost: 1000 }))], [block(SEOUL, item(2, SEOUL, { cost: '2500' }), item(3))]])).toBe(3500);
    const km = dayKm([item(1, SEOUL, { latitude: 37.5665, longitude: 126.978 }), item(2, BUSAN, { latitude: 35.1796, longitude: 129.0756 })]);
    expect(km).toBeGreaterThan(320);
  });

  it('응답(regions + regionIdx) 을 Day 별 블록으로 되돌린다', () => {
    const regions = [
      { dayNo: 1, sidoCode: 1, gugunCode: null, name: '서울', mode: null },
      { dayNo: 2, sidoCode: 35, gugunCode: 2, name: '경주시', mode: 'CAR' },
    ];
    const items = [{ attractionNo: 5, regionIdx: 1 }, { attractionNo: 6, regionIdx: 0 }];
    const days = daysFromDetail(regions, items, 3);
    expect(days.map((d) => d.length)).toEqual([1, 1, 0]);
    expect(days[1][0]).toMatchObject({ name: '경주시', mode: 'CAR', gugunCode: 2 });
    expect(nos(days[0][0])).toEqual([6]);
  });

  it('저장 본문은 블록을 Day 순으로 펴고 장소에 regionIdx 를 단다', () => {
    const body = buildPlanBody({
      title: ' 새 여행 ', startDate: '2026-12-01', endDate: '2026-12-02', budget: 0, memo: '', isPublic: false,
      defaultMode: 'CAR', autoWalk: false,
      days: [[block(SEOUL, item(5))], [{ ...block(BUSAN, item(6, BUSAN, { cost: 0 }), item(7, BUSAN, { visitTime: '10:00', pinned: true })), mode: 'WALK' }]],
    });
    expect(body.title).toBe('새 여행');
    expect(body.budget).toBeNull();
    expect(body).toMatchObject({ defaultMode: 'CAR', autoWalk: false });
    expect(body.regions.map(({ uid, ...r }) => r)).toEqual([
      { dayNo: 1, sidoCode: 1, gugunCode: null, mode: null },
      { dayNo: 2, sidoCode: 6, gugunCode: null, mode: 'WALK' },
    ]);
    // 안정 ID : 블록·장소 uid 를 그대로 보낸다 (서버가 저장해도 유지)
    expect(body.regions.every((r) => typeof r.uid === 'string' && r.uid.length === 36)).toBe(true);
    expect(body.items.map((i) => i.uid)).toEqual([5, 6, 7]);
    expect(body.items.map((i) => [i.dayNo, i.regionIdx, i.attractionNo])).toEqual([[1, 0, 5], [2, 1, 6], [2, 1, 7]]);
    expect(body.items[1].cost).toBe(0);
    expect(body.items[2]).toMatchObject({ visitTime: '10:00', pinned: true, legMode: null });
  });
});
