import { describe, expect, it } from 'vitest';
import { barSegments, busColor, optionMeta, shortName, subwayColor, timelineRows } from '@/utils/routeSteps';

const transit = {
  mode: 'TRANSIT', label: '버스+지하철', minutes: 60, meters: 30000, fare: 2800, transfers: 1, walkMinutes: 8,
  steps: [
    { type: 'WALKING', name: null, from: null, to: null, minutes: 5, meters: 320 },
    { type: 'SUBWAY', name: '수도권 3호선', from: '경복궁', to: '을지로3가', minutes: 10, meters: 3000, stops: 4 },
    { type: 'WALKING', name: null, minutes: 1, meters: 60 },
    { type: 'BUS', name: '5005/5007', from: '명동성당', to: '신갈오거리', minutes: 42, meters: 26000, stops: 12 },
    { type: 'WALKING', name: null, minutes: 3, meters: 200 },
  ],
};

describe('routeSteps', () => {
  it('색 : 지하철 노선색 · 버스 종류색', () => {
    expect(subwayColor('수도권 3호선')).toBe('#EF7C1C');
    expect(subwayColor('신분당선')).toBe('#D4003B');
    expect(busColor('M4101')).toBe('#E60012');
    expect(busColor('9401')).toBe('#E60012');
    expect(busColor('5005')).toBe('#5BB025');
    expect(busColor('472')).toBe('#3D5BAB');
  });

  it('짧은 이름', () => {
    expect(shortName({ type: 'SUBWAY', name: '수도권 3호선' })).toBe('3호선');
    expect(shortName({ type: 'BUS', name: '5005/5007' })).toBe('5005');
    expect(shortName({ type: 'ROAD', name: '경부고속도로' })).toBe('경부고속');
  });

  it('막대 : 1분 걷기는 빼고, 폭 합은 100', () => {
    const bar = barSegments(transit);
    expect(bar.map((s) => s.label)).toEqual(['5분', '3호선', '5005', '3분']);
    expect(bar[0].walk).toBe(true);
    expect(Math.round(bar.reduce((a, s) => a + s.pct, 0))).toBe(100);
    expect(bar[2].pct).toBeGreaterThan(bar[1].pct);
  });

  it('세로 노선도 : 출발 → 걷기 → 타는 곳 → 탄 구간 → 내리는 곳 … → 도착', () => {
    const rows = timelineRows(transit, '경복궁 궁궐', '한옥마을');
    expect(rows.map((r) => r.kind)).toEqual(['node', 'walk', 'node', 'ride', 'node', 'node', 'ride', 'node', 'walk', 'node']);
    expect(rows[0]).toMatchObject({ name: '경복궁 궁궐', sub: '출발' });
    expect(rows[3]).toMatchObject({ badge: '3호선', info: '4정거장 · 10분' });
    expect(rows[6].all).toBe('5005, 5007');
    expect(rows[rows.length - 1]).toMatchObject({ name: '한옥마을', sub: '도착' });
  });

  it('바로 갈아타면 점 하나 (내린 역 = 타는 역)', () => {
    const o = { steps: [
      { type: 'SUBWAY', name: '2호선', from: 'A', to: '환승역', minutes: 5, stops: 2 },
      { type: 'SUBWAY', name: '4호선', from: '환승역', to: 'B', minutes: 5, stops: 2 },
    ] };
    const rows = timelineRows(o, '출', '도');
    expect(rows.filter((r) => r.name === '환승역')).toHaveLength(1);
    expect(rows.find((r) => r.name === '환승역').sub).toBe('갈아타기');
  });

  it('자동차 : 도로 줄 · 통행료', () => {
    const car = { mode: 'CAR', label: '추천', minutes: 198, meters: 210000, fare: 11300,
      steps: [{ type: 'ROAD', name: '경부고속도로', minutes: 83, meters: 89000 }, { type: 'ROAD', name: '호남고속도로', minutes: 10, meters: 15000 }] };
    expect(timelineRows(car, 'a', 'b').map((r) => r.kind)).toEqual(['node', 'road', 'road', 'node']);
    expect(timelineRows(car, 'a', 'b')[1]).toMatchObject({ name: '경부고속도로', info: '1시간 23분 · 89km' });
    expect(optionMeta(car)).toEqual(['통행료 ₩11,300', '210km']);
    expect(optionMeta(transit)).toEqual(['환승 1회', '도보 8분', '₩2,800', '30km']);
  });
});
