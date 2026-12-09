import { describe, expect, it } from 'vitest';
import { buildPlanBody, newBlock } from '@/utils/plan';
import { buildLegs, effectiveLeg, ftKey, parseChoice, routeStepLines, routeSummary, toChoice } from '@/utils/route';

const A = { uid: 1, latitude: 37.5796, longitude: 126.9770, title: '경복궁', areaCode: 1 };
const B = { uid: 2, latitude: 37.5701, longitude: 126.9996, title: '광장시장', areaCode: 1 };
const opt = {
  mode: 'TRANSIT', label: '지하철', minutes: 33, meters: 4000, fare: 1650, transfers: 1, walkMinutes: 8,
  steps: [{ type: 'WALKING', minutes: 3 }, { type: 'SUBWAY', name: '3호선', from: '경복궁', to: '종로3가' }, { type: 'SUBWAY', name: '1호선' }],
  path: [[37.57, 126.97], [37.57, 126.99]],
};
const days = (b) => [[{ uid: 'S', mode: null, items: [A, b] }]];

describe('이동 방법 고르기', () => {
  it('고른 경로는 이 구간(출발·도착 좌표) 것일 때만 쓴다', () => {
    const choice = toChoice(opt, { from: A, to: B });
    expect(choice.ft).toBe(ftKey(A, B));

    const legs = buildLegs(days({ ...B, legChoice: JSON.stringify(choice) }), { defaultMode: 'CAR' });
    expect(legs[0]).toMatchObject({ mode: 'TRANSIT', auto: false });
    expect(legs[0].choice.minutes).toBe(33);

    // 장소 순서가 바뀌어 출발지가 달라지면 무시하고 자동(기본 수단)
    const other = { ...B, latitude: 37.6, legChoice: choice };
    const legs2 = buildLegs(days(other), { defaultMode: 'CAR', autoWalk: false });
    expect(legs2[0]).toMatchObject({ mode: 'CAR', auto: true, choice: null });
  });

  it('고른 경로가 있으면 그 시간·요금·경로선, 없으면 자동 결과', () => {
    const leg = { choice: toChoice(opt, { from: A, to: B }) };
    expect(effectiveLeg(leg, { get: () => ({ minutes: 20 }) })).toMatchObject({ minutes: 33, fare: 1650, chosen: true, estimated: false });
    expect(effectiveLeg({ choice: null }, { get: () => ({ minutes: 20 }) }).minutes).toBe(20);
  });

  it('단계 줄 : 걷기·탈것을 한 줄씩 (0분 걷기는 빼고, 정류장·정거장 수가 있으면 붙인다)', () => {
    expect(routeStepLines({ steps: [
      { type: 'WALKING', minutes: 3 }, { type: 'SUBWAY', name: '3호선', from: '경복궁', to: '종로3가', stops: 2 },
      { type: 'WALKING', minutes: 0 }, { type: 'BUS', name: '7212' },
    ] })).toEqual(['🚶 걷기 3분', '🚇 3호선 · 경복궁 ~ 종로3가 · 2정거장', '🚌 7212']);
    expect(routeStepLines({ label: '추천' })).toEqual([]);
    expect(routeStepLines(null)).toEqual([]);
  });

  it('요약 : 탄 것만 이어서, 자동차·도보는 라벨', () => {
    expect(routeSummary(opt)).toBe('🚇3호선 → 🚇1호선');
    expect(routeSummary({ label: '최단 거리', steps: [] })).toBe('최단 거리');
    expect(routeSummary({ label: '추정' })).toBe('');
  });

  it('저장할 때 JSON 문자열로, 깨진 값은 무시', () => {
    const blk = { ...newBlock(A), items: [A, { ...B, legChoice: toChoice(opt, { from: A, to: B }) }] };
    const body = buildPlanBody({ title: 't', startDate: '2026-12-01', endDate: '2026-12-01', days: [[blk]] });
    expect(typeof body.items[1].legChoice).toBe('string');
    expect(JSON.parse(body.items[1].legChoice).label).toBe('지하철');
    expect(body.items[0].legChoice).toBeNull();
    expect(parseChoice('{깨짐')).toBeNull();
  });
});
