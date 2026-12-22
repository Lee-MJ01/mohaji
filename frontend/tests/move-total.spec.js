import { describe, expect, it } from 'vitest';
import { newBlock, prevBlock } from '@/utils/plan';
import { moveTotals, rideMinutes } from '@/utils/moveTotal';

const place = (uid, sido, lat, lng) => ({ uid, attractionNo: 1, title: uid, areaCode: sido, latitude: lat, longitude: lng });
const blk = (...items) => ({ ...newBlock(items[0]), items });
const linksOf = (days) => days.map((bs, d) => bs.map((_, b) => prevBlock(days, d, b)));

describe('moveTotals — 하단 이동 합계', () => {
  it('시내 구간 + 도시 간 교통편 탑승 시간을 더하고, 교통편이 없으면 자동차 추정', () => {
    const seoul = blk(place('a', 1, 37.57, 126.98), place('b', 1, 37.58, 126.99));
    const busan = blk(place('c', 6, 35.15, 129.11));
    const seoul2 = blk(place('d', 1, 37.56, 126.97));
    const days = [[seoul, busan], [seoul2]];
    const legs = [{ kind: 'inner', km: 1.5, toUid: 'b' }];
    const res = () => ({ minutes: 20, estimated: false });
    const transits = { [busan.uid]: { mode: 'TRAIN', minutes: 150, fromLat: 37.55, fromLng: 126.97, toLat: 35.11, toLng: 129.04 } };
    const t = moveTotals({ legs, resOf: res, days, links: linksOf(days), transits, gapMinutes: () => 240 });
    expect(t.localMinutes).toBe(20);
    expect(t.intercityMinutes).toBe(150 + 240); // 열차 + 교통편 없는 부산 → 서울 (추정)
    expect(t.minutes).toBe(410);
    expect(t.estimated).toBe(true);
    expect(t.km).toBeGreaterThan(1.5 + 300); // 역 사이 직선거리 포함
  });

  it('탑승 시간은 소요 시간 → 출발·도착 시각 차이(자정 넘김 포함) 순', () => {
    expect(rideMinutes({ minutes: 70 })).toBe(70);
    expect(rideMinutes({ depTime: '2026-12-01T07:20:00', arrTime: '2026-12-01T09:50:00' })).toBe(150);
    expect(rideMinutes({ depTime: '2026-12-01T23:30:00', arrTime: '2026-12-01T01:00:00' })).toBe(90);
    expect(rideMinutes({ mode: 'TRAIN' })).toBeNull();
    expect(rideMinutes(null)).toBeNull();
  });
});
